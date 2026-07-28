package com.nextstop.itinerary;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nextstop.ai.AiRun;
import com.nextstop.ai.AiRunRepository;
import com.nextstop.ai.AiRunStatus;
import com.nextstop.auth.UserSession;
import com.nextstop.catalog.CityRepository;
import com.nextstop.common.ApiException;
import com.nextstop.match.MatchResult;
import com.nextstop.match.MatchResultRepository;
import com.nextstop.match.MatchScorer;
import com.nextstop.room.TripMember;
import com.nextstop.room.TripRoom;
import com.nextstop.room.TripRoomRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

@Service
public class ItineraryGenerationService {
    private static final TypeReference<List<MatchScorer.Score>> SCORES = new TypeReference<>() {};

    private final TripRoomRepository rooms;
    private final CityRepository cities;
    private final MatchResultRepository matches;
    private final AiRunRepository runs;
    private final ItineraryGenerationWorker worker;
    private final ObjectMapper mapper;

    public ItineraryGenerationService(
            TripRoomRepository rooms,
            CityRepository cities,
            MatchResultRepository matches,
            AiRunRepository runs,
            ItineraryGenerationWorker worker,
            ObjectMapper mapper
    ) {
        this.rooms = rooms;
        this.cities = cities;
        this.matches = matches;
        this.runs = runs;
        this.worker = worker;
        this.mapper = mapper;
    }

    @Transactional
    public AiRun start(
            String code,
            UUID requestedCityId,
            UUID baseItineraryId,
            String instruction,
            UserSession session
    ) {
        TripRoom room = rooms.findLockedByCode(normalize(code))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "没有找到这个旅行房间"));
        TripMember member = ItineraryService.requireMember(room, session);
        if (runs.countByRoomIdAndStatusIn(
                room.getId(), EnumSet.of(AiRunStatus.QUEUED, AiRunStatus.RUNNING)) > 0) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "这个房间已有一个 AI 任务正在运行");
        }
        if (runs.countByRoomIdAndCreatedAtAfter(
                room.getId(), Instant.now().minusSeconds(3600)) >= 3) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "每个房间每小时最多生成 3 次");
        }
        UUID cityId = requestedCityId == null ? topMatchedCity(room) : requestedCityId;
        if (!cities.existsById(cityId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "没有找到目标城市");
        }
        AiRun run = runs.saveAndFlush(new AiRun(
                room, member, baseItineraryId == null ? "ITINERARY_GENERATION" : "ITINERARY_ADJUSTMENT"));
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                worker.generate(run.getId(), cityId, baseItineraryId, instruction);
            }
        });
        return run;
    }

    private UUID topMatchedCity(TripRoom room) {
        MatchResult match = matches.findByRoomIdAndVoteRound(
                        room.getId(), room.getVoteRound())
                .orElseThrow(() -> new ApiException(
                        HttpStatus.CONFLICT, "请先完成双方目的地匹配，或明确传入 cityId"));
        try {
            List<MatchScorer.Score> scores = mapper.readValue(match.getRankedJson(), SCORES);
            if (scores.isEmpty()) {
                throw new ApiException(HttpStatus.CONFLICT, "当前匹配没有可生成行程的城市");
            }
            return scores.get(0).cityId();
        } catch (JsonProcessingException exception) {
            throw new ApiException(HttpStatus.CONFLICT, "匹配结果暂时不可用");
        }
    }

    private static String normalize(String code) {
        return code == null ? "" : code.trim().toUpperCase();
    }
}
