package com.nextstop.vote;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nextstop.auth.UserSession;
import com.nextstop.catalog.City;
import com.nextstop.catalog.CityRepository;
import com.nextstop.common.ApiException;
import com.nextstop.common.Hashing;
import com.nextstop.match.MatchCreatedEvent;
import com.nextstop.match.MatchResult;
import com.nextstop.match.MatchResultRepository;
import com.nextstop.match.MatchScorer;
import com.nextstop.room.MemberPreference;
import com.nextstop.room.TripMember;
import com.nextstop.room.TripRoom;
import com.nextstop.room.TripRoomRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

@Service
public class VoteService {
    private static final TypeReference<List<MatchScorer.Score>> SCORE_TYPE = new TypeReference<>() {};

    private final TripRoomRepository rooms;
    private final CityRepository cities;
    private final DestinationVoteRepository votes;
    private final VoteSubmissionRepository submissions;
    private final MatchResultRepository matches;
    private final MatchScorer scorer;
    private final ObjectMapper mapper;
    private final ApplicationEventPublisher eventPublisher;

    public VoteService(
            TripRoomRepository rooms,
            CityRepository cities,
            DestinationVoteRepository votes,
            VoteSubmissionRepository submissions,
            MatchResultRepository matches,
            MatchScorer scorer,
            ObjectMapper mapper,
            ApplicationEventPublisher eventPublisher
    ) {
        this.rooms = rooms;
        this.cities = cities;
        this.votes = votes;
        this.submissions = submissions;
        this.matches = matches;
        this.scorer = scorer;
        this.mapper = mapper;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public VoteState set(String code, UUID cityId, VotePreference preference, UserSession session) {
        TripRoom room = lockedRoom(code);
        TripMember member = member(room, session);
        ensureNotSubmitted(room, member);
        City city = cities.findById(cityId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "没有找到这座城市"));
        DestinationVote vote = votes.findByRoomIdAndMemberIdAndCityIdAndVoteRound(
                        room.getId(), member.getId(), cityId, room.getVoteRound())
                .orElseGet(() -> new DestinationVote(
                        room, member, city, room.getVoteRound(), preference));
        vote.update(preference);
        votes.save(vote);
        return state(room, member);
    }

    @Transactional
    public VoteState delete(String code, UUID cityId, UserSession session) {
        TripRoom room = lockedRoom(code);
        TripMember member = member(room, session);
        ensureNotSubmitted(room, member);
        votes.findByRoomIdAndMemberIdAndCityIdAndVoteRound(
                room.getId(), member.getId(), cityId, room.getVoteRound()).ifPresent(votes::delete);
        return state(room, member);
    }

    @Transactional
    public VoteState submit(String code, UserSession session) {
        TripRoom room = lockedRoom(code);
        TripMember member = member(room, session);
        if (room.getMembers().size() != 2) {
            throw new ApiException(HttpStatus.CONFLICT, "需要两位成员加入后才能封存选择");
        }
        if (submissions.findByRoomIdAndMemberIdAndVoteRound(
                room.getId(), member.getId(), room.getVoteRound()).isEmpty()) {
            long positive = memberVotes(room, member).stream()
                    .filter(vote -> vote.getPreference().positive()).count();
            if (positive < 3 || positive > 10) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "提交前请选择 3–10 座正向候选城市");
            }
            submissions.saveAndFlush(new VoteSubmission(room, member, room.getVoteRound()));
        }

        if (submissions.findByRoomIdAndVoteRound(room.getId(), room.getVoteRound()).size() == 2
                && matches.findByRoomIdAndVoteRound(room.getId(), room.getVoteRound()).isEmpty()) {
            createMatch(room);
        }
        return state(room, member);
    }

    @Transactional
    public VoteState withdraw(String code, UserSession session) {
        TripRoom room = lockedRoom(code);
        TripMember member = member(room, session);
        MatchResult revealed = matches.findByRoomIdAndVoteRound(
                room.getId(), room.getVoteRound()).orElse(null);
        if (revealed != null) {
            room.nextVoteRound();
            rooms.save(room);
        } else {
            submissions.findByRoomIdAndMemberIdAndVoteRound(
                    room.getId(), member.getId(), room.getVoteRound()).ifPresent(submissions::delete);
        }
        return state(room, member);
    }

    @Transactional(readOnly = true)
    public VoteState state(String code, UserSession session) {
        TripRoom room = findRoom(code);
        return state(room, member(room, session));
    }

    @Transactional(readOnly = true)
    public MatchDto match(String code, UserSession session) {
        TripRoom room = findRoom(code);
        TripMember current = member(room, session);
        List<VoteSubmission> roundSubmissions =
                submissions.findByRoomIdAndVoteRound(room.getId(), room.getVoteRound());
        boolean submittedByMe = roundSubmissions.stream()
                .anyMatch(value -> value.getMember().getId().equals(current.getId()));
        boolean partnerSubmitted = roundSubmissions.stream()
                .anyMatch(value -> !value.getMember().getId().equals(current.getId()));
        if (roundSubmissions.size() < 2) {
            return new MatchDto(
                    false, submittedByMe, partnerSubmitted, List.of(), room.getVoteRound(),
                    "等待双方封存候选城市后揭晓", null, null);
        }
        MatchResult result = matches.findByRoomIdAndVoteRound(room.getId(), room.getVoteRound())
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "匹配结果仍在生成"));
        List<MatchScorer.Score> scores = readScores(result.getRankedJson());
        List<MatchItemDto> items = IntStream.range(0, scores.size())
                .mapToObj(index -> MatchItemDto.from(scores.get(index), index + 1))
                .toList();
        return new MatchDto(
                true, submittedByMe, partnerSubmitted, items, room.getVoteRound(),
                items.isEmpty() ? "双方候选中暂时没有可用的折中城市" : null,
                fingerprint(room, result),
                result.getCreatedAt());
    }

    @Transactional(readOnly = true)
    public RevealedDestination requireRevealedDestination(
            String code,
            UserSession session,
            UUID cityId,
            Integer requestedRound,
            String requestedFingerprint
    ) {
        TripRoom room = findRoom(code);
        member(room, session);
        if (requestedRound == null || requestedRound != room.getVoteRound()) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "匹配轮次已经变化，请刷新匹配结果后重新确认。");
        }
        if (submissions.findByRoomIdAndVoteRound(
                room.getId(), room.getVoteRound()).size() < 2) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "双方封存候选城市后才能确认共同目的地。");
        }
        MatchResult result = matches.findByRoomIdAndVoteRound(
                        room.getId(), room.getVoteRound())
                .orElseThrow(() -> new ApiException(
                        HttpStatus.CONFLICT,
                        "匹配结果仍在生成，请稍后再试。"));
        String serverFingerprint = fingerprint(room, result);
        if (requestedFingerprint == null
                || requestedFingerprint.isBlank()
                || !serverFingerprint.equals(requestedFingerprint)) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "匹配结果已经更新，请刷新后重新确认。");
        }
        boolean ranked = readScores(result.getRankedJson()).stream()
                .anyMatch(score -> score.cityId().equals(cityId));
        if (!ranked) {
            throw new ApiException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "只能从当前已揭晓的匹配结果中选择共同目的地。");
        }
        return new RevealedDestination(
                cityId, room.getVoteRound(), serverFingerprint);
    }

    private static String fingerprint(TripRoom room, MatchResult result) {
        return Hashing.sha256(
                room.getId() + ":" + room.getVoteRound() + ":"
                        + result.getRankedJson());
    }

    private VoteState state(TripRoom room, TripMember member) {
        List<DestinationVote> memberVotes = memberVotes(room, member);
        List<VoteDto> ownVotes = memberVotes.stream().map(VoteDto::from).toList();
        int positiveCount = (int) memberVotes.stream()
                .filter(value -> value.getPreference().positive()).count();
        List<VoteSubmission> roundSubmissions =
                submissions.findByRoomIdAndVoteRound(room.getId(), room.getVoteRound());
        boolean submitted = roundSubmissions.stream()
                .anyMatch(value -> value.getMember().getId().equals(member.getId()));
        boolean revealed = roundSubmissions.size() == 2
                && matches.findByRoomIdAndVoteRound(room.getId(), room.getVoteRound()).isPresent();
        return new VoteState(
                room.getVoteRound(), submitted, roundSubmissions.size(), revealed,
                positiveCount, ownVotes);
    }

    private List<DestinationVote> memberVotes(TripRoom room, TripMember member) {
        return votes.findByRoomIdAndMemberIdAndVoteRound(
                room.getId(), member.getId(), room.getVoteRound());
    }

    private void createMatch(TripRoom room) {
        List<DestinationVote> allVotes =
                votes.findByRoomIdAndVoteRound(room.getId(), room.getVoteRound());
        List<TripMember> members = room.getMembers();
        TripMember first = members.get(0);
        TripMember second = members.get(1);
        Map<UUID, City> candidateCities = new HashMap<>();
        Map<UUID, VotePreference> firstVotes = new HashMap<>();
        Map<UUID, VotePreference> secondVotes = new HashMap<>();
        for (DestinationVote vote : allVotes) {
            candidateCities.put(vote.getCity().getId(), vote.getCity());
            if (vote.getMember().getId().equals(first.getId())) {
                firstVotes.put(vote.getCity().getId(), vote.getPreference());
            } else if (vote.getMember().getId().equals(second.getId())) {
                secondVotes.put(vote.getCity().getId(), vote.getPreference());
            }
        }
        int sharedInterests = sharedInterests(first, second);
        boolean samePace = first.getPreference() != null && second.getPreference() != null
                && first.getPreference().getPace() == second.getPreference().getPace();
        String travelSeason = travelSeason(room.getStartDate());
        List<MatchScorer.Candidate> candidates = candidateCities.values().stream()
                .map(city -> new MatchScorer.Candidate(
                        city.getId(), city.getName(),
                        firstVotes.get(city.getId()), secondVotes.get(city.getId()),
                        sharedInterests, samePace,
                        seasonAffinity(city.getRecommendedSeasons(), travelSeason),
                        travelSeason))
                .toList();
        try {
            MatchResult result = matches.save(new MatchResult(
                    room, room.getVoteRound(), mapper.writeValueAsString(scorer.rank(candidates))));
            eventPublisher.publishEvent(new MatchCreatedEvent(result.getId()));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to store match result", exception);
        }
    }

    private static int sharedInterests(TripMember first, TripMember second) {
        MemberPreference left = first.getPreference();
        MemberPreference right = second.getPreference();
        if (left == null || right == null) return 0;
        Set<String> shared = new HashSet<>(left.getInterests());
        shared.retainAll(right.getInterests());
        return shared.size();
    }

    private static String travelSeason(LocalDate date) {
        if (date == null) return null;
        return switch (date.getMonthValue()) {
            case 3, 4, 5 -> "春季";
            case 6, 7, 8 -> "夏季";
            case 9, 10, 11 -> "秋季";
            default -> "冬季";
        };
    }

    private static MatchScorer.SeasonAffinity seasonAffinity(
            String recommendedSeasons,
            String travelSeason
    ) {
        if (recommendedSeasons == null || recommendedSeasons.isBlank() || travelSeason == null) {
            return MatchScorer.SeasonAffinity.UNKNOWN;
        }
        if (recommendedSeasons.contains("全年")
                || recommendedSeasons.contains("四季")
                || recommendedSeasons.contains(travelSeason)) {
            return MatchScorer.SeasonAffinity.MATCH;
        }
        return MatchScorer.SeasonAffinity.MISMATCH;
    }

    private List<MatchScorer.Score> readScores(String json) {
        try {
            return mapper.readValue(json, SCORE_TYPE);
        } catch (JsonProcessingException exception) {
            return new ArrayList<>();
        }
    }

    private TripRoom lockedRoom(String code) {
        return rooms.findLockedByCode(normalize(code))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "没有找到这个旅行房间"));
    }

    private TripRoom findRoom(String code) {
        return rooms.findByCodeIgnoreCase(normalize(code))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "没有找到这个旅行房间"));
    }

    private static TripMember member(TripRoom room, UserSession session) {
        return room.getMembers().stream()
                .filter(value -> value.getSession().getId().equals(session.getId()))
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "请先加入这个旅行房间"));
    }

    private void ensureNotSubmitted(TripRoom room, TripMember member) {
        if (submissions.findByRoomIdAndMemberIdAndVoteRound(
                room.getId(), member.getId(), room.getVoteRound()).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "选择已经封存，请先撤回提交");
        }
    }

    private static String normalize(String code) {
        return code == null ? "" : code.trim().toUpperCase();
    }

    public record VoteDto(UUID cityId, String cityName, VotePreference value) {
        static VoteDto from(DestinationVote vote) {
            return new VoteDto(
                    vote.getCity().getId(), vote.getCity().getName(), vote.getPreference());
        }
    }

    public record VoteState(
            int voteRound,
            boolean submitted,
            int submittedMemberCount,
            boolean revealed,
            int positiveCount,
            List<VoteDto> votes
    ) {}

    public record MatchItemDto(
            UUID cityId,
            int score,
            List<String> reasons,
            String explanation,
            int rank,
            boolean sharedChoice
    ) {
        static MatchItemDto from(MatchScorer.Score score, int rank) {
            return new MatchItemDto(
                    score.cityId(), score.score(), score.evidence(),
                    score.explanation(), rank, score.sharedChoice());
        }
    }

    public record MatchDto(
            boolean revealed,
            boolean submittedByMe,
            boolean partnerSubmitted,
            List<MatchItemDto> results,
            int round,
            String message,
            String matchFingerprint,
            Instant revealedAt
    ) {}

    public record RevealedDestination(
            UUID cityId,
            int matchRound,
            String matchFingerprint
    ) {}
}
