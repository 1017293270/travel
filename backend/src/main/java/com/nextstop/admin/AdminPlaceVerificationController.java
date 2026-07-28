package com.nextstop.admin;

import com.nextstop.catalog.PlaceVerificationQueue;
import com.nextstop.common.ApiResponse;
import com.nextstop.job.SyncJob;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/places")
public class AdminPlaceVerificationController {
    private final PlaceVerificationQueue queue;
    private final AuditService audit;

    public AdminPlaceVerificationController(
            PlaceVerificationQueue queue,
            AuditService audit
    ) {
        this.queue = queue;
        this.audit = audit;
    }

    @PostMapping("/{placeId}/verify")
    @ResponseStatus(HttpStatus.ACCEPTED)
    ApiResponse<AdminController.SyncJobDto> verify(
            @PathVariable UUID placeId,
            Authentication authentication
    ) {
        SyncJob job = queue.queue(placeId);
        audit.record(authentication, "QUEUE_AI_WEB_VERIFY", "place", placeId.toString());
        return ApiResponse.of(AdminController.SyncJobDto.from(job));
    }
}
