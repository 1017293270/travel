package com.nextstop.itinerary;

import com.nextstop.ai.AiRun;
import com.nextstop.ai.AiRunRepository;
import com.nextstop.ai.AiRunStatus;
import com.nextstop.auth.UserSession;
import com.nextstop.catalog.CityRepository;
import com.nextstop.common.ApiException;
import com.nextstop.readiness.TripReadiness;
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
import java.util.UUID;

@Service
public class ItineraryGenerationService {
    private final TripRoomRepository rooms;
    private final CityRepository cities;
    private final AiRunRepository runs;
    private final ItineraryGenerationWorker worker;
    private final TripReadiness readiness;

    public ItineraryGenerationService(
            TripRoomRepository rooms,
            CityRepository cities,
            AiRunRepository runs,
            ItineraryGenerationWorker worker,
            TripReadiness readiness
    ) {
        this.rooms = rooms;
        this.cities = cities;
        this.runs = runs;
        this.worker = worker;
        this.readiness = readiness;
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
        TripReadiness.MemberReply currentReadiness = readiness.exchange(
                new TripReadiness.Inspect(
                        new TripReadiness.RoomCode(room.getCode()),
                        new TripReadiness.AuthenticatedActor(session.getId())));
        UUID finalDestination =
                currentReadiness.view().finalDestinationCityId();
        if (finalDestination == null) {
            throw new ApiException(
                    HttpStatus.CONFLICT, "请先由双方确认共同目的地");
        }
        UUID cityId = requestedCityId == null ? finalDestination : requestedCityId;
        readiness.confirmedForPlanning(
                new TripReadiness.PlanningRequest(room.getId(), cityId));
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

    private static String normalize(String code) {
        return code == null ? "" : code.trim().toUpperCase();
    }
}
