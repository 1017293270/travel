package com.nextstop.itinerary;

import com.nextstop.ai.AiJobService;
import com.nextstop.ai.AiRun;
import com.nextstop.auth.SessionService;
import com.nextstop.common.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/rooms/{code}")
public class ItineraryController {
    private final ItineraryService itineraries;
    private final ItineraryGenerationService generations;
    private final AiJobService jobs;
    private final SessionService sessions;

    public ItineraryController(
            ItineraryService itineraries,
            ItineraryGenerationService generations,
            AiJobService jobs,
            SessionService sessions
    ) {
        this.itineraries = itineraries;
        this.generations = generations;
        this.jobs = jobs;
        this.sessions = sessions;
    }

    @GetMapping("/itineraries")
    ApiResponse<List<ItineraryDtos.ItineraryDto>> list(
            @PathVariable String code,
            HttpServletRequest request
    ) {
        return ApiResponse.of(itineraries.list(code, sessions.current(request)));
    }

    @PostMapping("/itinerary-generations")
    ResponseEntity<ApiResponse<ItineraryDtos.AiJobDto>> generate(
            @PathVariable String code,
            @RequestBody(required = false) ItineraryDtos.GenerationRequest input,
            HttpServletRequest request
    ) {
        UUID cityId = input == null ? null : input.cityId();
        AiRun run = generations.start(
                code, cityId, null, null, sessions.current(request));
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(ApiResponse.of(ItineraryDtos.AiJobDto.from(run, jobs.configured())));
    }

    @PostMapping("/itineraries/{draftId}/activate")
    ApiResponse<ItineraryDtos.ItineraryDto> activate(
            @PathVariable String code,
            @PathVariable UUID draftId,
            HttpServletRequest request
    ) {
        return ApiResponse.of(
                itineraries.activate(code, draftId, sessions.current(request)));
    }

    @PatchMapping("/itineraries/{versionId}")
    ApiResponse<ItineraryDtos.ItineraryDto> update(
            @PathVariable String code,
            @PathVariable UUID versionId,
            @Valid @RequestBody ItineraryDtos.UpdateRequest input,
            HttpServletRequest request
    ) {
        return ApiResponse.of(
                itineraries.update(code, versionId, input, sessions.current(request)));
    }

    @PostMapping("/itineraries/{versionId}/adjustments")
    ResponseEntity<ApiResponse<ItineraryDtos.AiJobDto>> adjust(
            @PathVariable String code,
            @PathVariable UUID versionId,
            @Valid @RequestBody ItineraryDtos.AdjustmentRequest input,
            HttpServletRequest request
    ) {
        List<ItineraryDtos.ItineraryDto> current =
                itineraries.list(code, sessions.current(request));
        ItineraryDtos.ItineraryDto base = current.stream()
                .filter(value -> value.id().equals(versionId))
                .findFirst()
                .orElseThrow(() -> new com.nextstop.common.ApiException(
                        HttpStatus.NOT_FOUND, "没有找到这版行程"));
        AiRun run = generations.start(
                code, base.cityId(), versionId, input.instruction(),
                sessions.current(request));
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(ApiResponse.of(ItineraryDtos.AiJobDto.from(run, jobs.configured())));
    }
}
