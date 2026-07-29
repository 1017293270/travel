package com.nextstop.readiness;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ReadinessDtos {
    private ReadinessDtos() {}

    public record MemberDto(
            UUID id,
            String displayName,
            String color,
            String avatarUrl,
            boolean isCurrent
    ) {}

    public record ConfirmationDto(
            UUID memberId,
            String status,
            Instant confirmedAt
    ) {}

    public record DestinationDto(
            UUID cityId,
            String cityName,
            long revision,
            boolean finalized,
            Integer matchRound,
            String matchFingerprint,
            List<ConfirmationDto> confirmations
    ) {}

    public record ConstraintDto(
            UUID memberId,
            String earliestStartTime,
            String latestEndTime,
            String walkingTolerance,
            List<String> transportPreferences,
            List<String> dietaryNeeds,
            List<String> accessibilityNeeds,
            String notes,
            Instant updatedAt
    ) {}

    public record AnchorDto(
            UUID id,
            String kind,
            String title,
            OffsetDateTime startsAt,
            OffsetDateTime endsAt,
            String location,
            String reference,
            OffsetDateTime remindAt,
            String notes,
            Map<String, Object> details,
            String source,
            String status,
            UUID createdByMemberId,
            UUID updatedByMemberId,
            long version,
            Instant updatedAt
    ) {}

    public record TaskDto(
            UUID id,
            String title,
            String status,
            UUID assigneeMemberId,
            OffsetDateTime dueAt,
            UUID anchorId,
            int position,
            long version,
            UUID updatedByMemberId,
            String notes
    ) {}

    public record ItineraryApprovalDto(
            UUID draftId,
            String draftTitle,
            long draftVersion,
            String planningFactsHash,
            List<ConfirmationDto> confirmations,
            boolean approved,
            boolean stale
    ) {}

    public record Snapshot(
            String roomCode,
            long revision,
            long planningInputVersion,
            String factsHash,
            List<MemberDto> members,
            DestinationDto destination,
            List<ConstraintDto> constraints,
            List<AnchorDto> anchors,
            List<TaskDto> tasks,
            ItineraryApprovalDto itineraryApproval,
            String calendarUrl
    ) {}

    public record DestinationChoiceRequest(
            @NotNull UUID cityId,
            Integer matchRound,
            @Size(max = 128) String matchFingerprint,
            boolean confirmed,
            long expectedRevision,
            @NotNull UUID commandId
    ) {}

    public record ProfileRequest(
            String earliestStartTime,
            String latestEndTime,
            String walkingTolerance,
            @Size(max = 20) List<@Size(max = 80) String> transportPreferences,
            @Size(max = 20) List<@Size(max = 80) String> dietaryNeeds,
            @Size(max = 20) List<@Size(max = 80) String> accessibilityNeeds,
            @Size(max = 1000) String notes,
            long expectedRevision,
            @NotNull UUID commandId
    ) {}

    public record AnchorRequest(
            @NotNull TripReadiness.AnchorKind kind,
            @NotNull TripReadiness.AnchorStatus status,
            @NotBlank @Size(max = 160) String title,
            OffsetDateTime startsAt,
            OffsetDateTime endsAt,
            @Size(max = 240) String location,
            @Size(max = 160) String reference,
            OffsetDateTime remindAt,
            @Size(max = 2000) String notes,
            @Size(max = 20) Map<@Size(max = 60) String, Object> details,
            Long expectedVersion,
            long expectedRevision,
            @NotNull UUID commandId,
            UUID prefillTicketId,
            String prefillProof
    ) {}

    public record TaskRequest(
            @NotBlank @Size(max = 160) String title,
            @NotNull TripReadiness.TaskStatus status,
            UUID assigneeMemberId,
            OffsetDateTime dueAt,
            UUID anchorId,
            UUID beforeId,
            UUID afterId,
            @Size(max = 2000) String notes,
            Long expectedVersion,
            long expectedRevision,
            @NotNull UUID commandId
    ) {}

    public record DeleteRequest(
            long expectedRevision,
            Long expectedVersion,
            @NotNull UUID commandId
    ) {}

    public record RestoreRequest(
            long expectedRevision,
            @NotNull UUID commandId
    ) {}

    public record PrefillRequest(
            @NotBlank @Size(max = 4000) String orderText
    ) {}

    public record PrefillDto(
            UUID id,
            String status,
            OrderPrefillService.Candidate input,
            double confidence,
            List<String> warnings,
            String proof,
            String error
    ) {}

    public record ApprovalRequest(
            boolean approved,
            long expectedRevision,
            long draftVersion,
            @NotBlank @Size(max = 64) String planningFactsHash,
            @NotNull UUID commandId
    ) {}
}
