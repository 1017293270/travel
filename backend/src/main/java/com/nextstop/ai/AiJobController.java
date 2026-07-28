package com.nextstop.ai;

import com.nextstop.auth.SessionService;
import com.nextstop.common.ApiResponse;
import com.nextstop.itinerary.ItineraryDtos;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/ai/jobs")
public class AiJobController {
    private final AiJobService jobs;
    private final AiJobEventHub events;
    private final SessionService sessions;

    public AiJobController(
            AiJobService jobs,
            AiJobEventHub events,
            SessionService sessions
    ) {
        this.jobs = jobs;
        this.events = events;
        this.sessions = sessions;
    }

    @GetMapping("/{jobId}")
    ApiResponse<ItineraryDtos.AiJobDto> get(
            @PathVariable UUID jobId,
            HttpServletRequest request
    ) {
        return ApiResponse.of(jobs.get(jobId, sessions.current(request)));
    }

    @GetMapping(path = "/{jobId}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    SseEmitter events(@PathVariable UUID jobId, HttpServletRequest request) {
        ItineraryDtos.AiJobDto job = jobs.get(jobId, sessions.current(request));
        return events.subscribe(jobId, job, job.status().terminal());
    }

    @DeleteMapping("/{jobId}")
    ApiResponse<ItineraryDtos.AiJobDto> cancel(
            @PathVariable UUID jobId,
            HttpServletRequest request
    ) {
        ItineraryDtos.AiJobDto job = jobs.cancel(jobId, sessions.current(request));
        events.publish(jobId, job, true);
        return ApiResponse.of(job);
    }
}
