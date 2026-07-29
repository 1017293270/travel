package com.nextstop.vote;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nextstop.auth.UserSession;
import com.nextstop.auth.UserSessionRepository;
import com.nextstop.catalog.City;
import com.nextstop.catalog.CityRepository;
import com.nextstop.catalog.Province;
import com.nextstop.catalog.ProvinceRepository;
import com.nextstop.common.ApiException;
import com.nextstop.match.MatchResult;
import com.nextstop.match.MatchResultRepository;
import com.nextstop.match.MatchScorer;
import com.nextstop.room.MemberRole;
import com.nextstop.room.TripMember;
import com.nextstop.room.TripRoom;
import com.nextstop.room.TripRoomRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class DestinationConfirmationGuardTest {
    @Autowired VoteService votes;
    @Autowired UserSessionRepository sessions;
    @Autowired TripRoomRepository rooms;
    @Autowired ProvinceRepository provinces;
    @Autowired CityRepository cities;
    @Autowired VoteSubmissionRepository submissions;
    @Autowired MatchResultRepository matches;
    @Autowired ObjectMapper mapper;

    @Test
    void onlyAcceptsCitiesFromTheCurrentRevealedMatch() throws Exception {
        UserSession first =
                sessions.save(new UserSession("destination-guard-first"));
        UserSession second =
                sessions.save(new UserSession("destination-guard-second"));
        TripRoom room = new TripRoom(
                "GRD001",
                "Destination guard",
                LocalDate.now().plusDays(10),
                LocalDate.now().plusDays(13),
                4_000,
                first.getId());
        room.addMember(new TripMember(
                room, first, "First", "Shanghai", "#C2402A", MemberRole.OWNER));
        room.addMember(new TripMember(
                room, second, "Second", "Hangzhou", "#2E4A45", MemberRole.GUEST));
        TripRoom savedRoom = rooms.saveAndFlush(room);

        Province province =
                provinces.save(new Province("980000", "Guard", "Guard", 98));
        City rankedCity = cities.save(new City(
                province,
                "980100",
                "Ranked city",
                new BigDecimal("120.1000000"),
                new BigDecimal("30.1000000")));
        submissions.save(new VoteSubmission(
                savedRoom,
                savedRoom.getMembers().get(0),
                savedRoom.getVoteRound()));
        submissions.save(new VoteSubmission(
                savedRoom,
                savedRoom.getMembers().get(1),
                savedRoom.getVoteRound()));
        matches.save(new MatchResult(
                savedRoom,
                savedRoom.getVoteRound(),
                mapper.writeValueAsString(List.of(new MatchScorer.Score(
                        rankedCity.getId(),
                        rankedCity.getName(),
                        95,
                        true,
                        "Shared choice",
                        List.of("Both selected it"))))));

        VoteService.MatchDto match = votes.match(savedRoom.getCode(), first);
        VoteService.RevealedDestination accepted =
                votes.requireRevealedDestination(
                        savedRoom.getCode(),
                        first,
                        rankedCity.getId(),
                        match.round(),
                        match.matchFingerprint());

        assertThat(accepted.cityId()).isEqualTo(rankedCity.getId());
        assertThatThrownBy(() -> votes.requireRevealedDestination(
                savedRoom.getCode(),
                first,
                UUID.randomUUID(),
                match.round(),
                match.matchFingerprint()))
                .isInstanceOfSatisfying(ApiException.class, exception ->
                        assertThat(exception.status())
                                .isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));
        assertThatThrownBy(() -> votes.requireRevealedDestination(
                savedRoom.getCode(),
                first,
                rankedCity.getId(),
                match.round(),
                "stale-fingerprint"))
                .isInstanceOfSatisfying(ApiException.class, exception ->
                        assertThat(exception.status()).isEqualTo(HttpStatus.CONFLICT));
    }
}
