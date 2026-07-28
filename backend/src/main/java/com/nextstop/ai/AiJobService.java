package com.nextstop.ai;

import com.nextstop.auth.UserSession;
import com.nextstop.common.ApiException;
import com.nextstop.itinerary.ItineraryDtos;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class AiJobService {
    private final AiRunRepository runs;
    private final ObjectProvider<AiPlanner> planners;

    public AiJobService(AiRunRepository runs, ObjectProvider<AiPlanner> planners) {
        this.runs = runs;
        this.planners = planners;
    }

    @Transactional(readOnly = true)
    public ItineraryDtos.AiJobDto get(UUID id, UserSession session) {
        AiRun run = requireRun(id);
        requireMember(run, session);
        return dto(run);
    }

    @Transactional
    public ItineraryDtos.AiJobDto cancel(UUID id, UserSession session) {
        AiRun run = requireRun(id);
        requireMember(run, session);
        run.cancel();
        return dto(run);
    }

    public boolean configured() {
        return planners.orderedStream().anyMatch(AiPlanner::configured);
    }

    private ItineraryDtos.AiJobDto dto(AiRun run) {
        return ItineraryDtos.AiJobDto.from(run, configured());
    }

    private AiRun requireRun(UUID id) {
        return runs.findWithRoomAndMemberById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "没有找到这个 AI 任务"));
    }

    private static void requireMember(AiRun run, UserSession session) {
        boolean member = run.getRoom().getMembers().stream()
                .anyMatch(value -> value.getSession().getId().equals(session.getId()));
        if (!member) {
            throw new ApiException(HttpStatus.FORBIDDEN, "不能查看其他房间的 AI 任务");
        }
    }
}
