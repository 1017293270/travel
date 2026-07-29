package com.nextstop.readiness;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The only public application seam for the collaborative pre-trip workspace.
 */
public interface TripReadiness {
    MemberReply exchange(MemberRequest request);

    ConfirmedPlanningFacts confirmedForPlanning(PlanningRequest request);

    record RoomCode(String value) {
        public RoomCode {
            if (value == null || value.isBlank()) {
                throw new IllegalArgumentException("room code is required");
            }
        }
    }

    record AuthenticatedActor(UUID sessionId) {
        public AuthenticatedActor {
            if (sessionId == null) {
                throw new IllegalArgumentException("session id is required");
            }
        }
    }

    sealed interface MemberRequest permits Inspect, Act {}

    record Inspect(RoomCode room, AuthenticatedActor actor) implements MemberRequest {}

    record Act(
            RoomCode room,
            AuthenticatedActor actor,
            long expectedRevision,
            UUID commandId,
            Intent intent
    ) implements MemberRequest {}

    sealed interface Intent permits EditReadiness, UpdateProfile, StartOrderPrefill,
            AcceptOrderPrefill, SetConfirmation {}

    record EditReadiness(EditBatch edits) implements Intent {}

    record UpdateProfile(Map<String, String> constraints) implements Intent {}

    record StartOrderPrefill(String orderText, Locale locale) implements Intent {}

    record AcceptOrderPrefill(
            UUID previewId,
            String proof,
            List<AnchorInput> reviewedAnchors
    ) implements Intent {}

    record SetConfirmation(DecisionRef target, boolean confirmed) implements Intent {}

    sealed interface DecisionRef permits DestinationDecision, ItineraryDecision {}

    record DestinationDecision(
            UUID cityId,
            int matchRound,
            String matchFingerprint
    ) implements DecisionRef {}

    record ItineraryDecision(
            UUID draftId,
            long draftVersion,
            String planningFactsHash
    ) implements DecisionRef {}

    record EditBatch(
            List<AnchorInput> upsertAnchors,
            Set<UUID> retireAnchorIds,
            List<TaskInput> upsertTasks,
            Set<UUID> deleteTaskIds,
            Set<UUID> restoreTaskIds
    ) {
        public EditBatch {
            upsertAnchors = upsertAnchors == null ? List.of() : List.copyOf(upsertAnchors);
            retireAnchorIds = retireAnchorIds == null ? Set.of() : Set.copyOf(retireAnchorIds);
            upsertTasks = upsertTasks == null ? List.of() : List.copyOf(upsertTasks);
            deleteTaskIds = deleteTaskIds == null ? Set.of() : Set.copyOf(deleteTaskIds);
            restoreTaskIds = restoreTaskIds == null ? Set.of() : Set.copyOf(restoreTaskIds);
        }
    }

    enum AnchorKind {
        TRANSPORT, LODGING, RESERVATION, OTHER
    }

    enum AnchorStatus {
        PLANNED, CONFIRMED, CANCELLED
    }

    enum AnchorSource {
        MANUAL, PREFILL
    }

    record AnchorInput(
            UUID id,
            AnchorKind kind,
            AnchorStatus status,
            String title,
            OffsetDateTime startsAt,
            OffsetDateTime endsAt,
            String location,
            String bookingReference,
            OffsetDateTime remindAt,
            String notes,
            Map<String, String> details
    ) {
        public AnchorInput(
                UUID id,
                AnchorKind kind,
                AnchorStatus status,
                String title,
                OffsetDateTime startsAt,
                OffsetDateTime endsAt,
                String location,
                String bookingReference,
                String notes,
                Map<String, String> details
        ) {
            this(
                    id,
                    kind,
                    status,
                    title,
                    startsAt,
                    endsAt,
                    location,
                    bookingReference,
                    null,
                    notes,
                    details);
        }

        public AnchorInput(
                UUID id,
                AnchorKind kind,
                String title,
                OffsetDateTime startsAt,
                OffsetDateTime endsAt,
                String location,
                String bookingReference,
                String notes,
                Map<String, String> details
        ) {
            this(
                    id,
                    kind,
                    AnchorStatus.PLANNED,
                    title,
                    startsAt,
                    endsAt,
                    location,
                    bookingReference,
                    null,
                    notes,
                    details);
        }
    }

    record TaskInput(
            UUID id,
            String title,
            String notes,
            UUID assigneeMemberId,
            OffsetDateTime dueAt,
            UUID anchorId,
            TaskStatus status,
            Integer sortOrder
    ) {
        public TaskInput(
                UUID id,
                String title,
                String notes,
                UUID assigneeMemberId,
                OffsetDateTime dueAt,
                TaskStatus status,
                Integer sortOrder
        ) {
            this(
                    id,
                    title,
                    notes,
                    assigneeMemberId,
                    dueAt,
                    null,
                    status,
                    sortOrder);
        }

        public TaskInput(
                UUID id,
                String title,
                String notes,
                UUID assigneeMemberId,
                OffsetDateTime dueAt,
                boolean completed,
                Integer sortOrder
        ) {
            this(
                    id,
                    title,
                    notes,
                    assigneeMemberId,
                    dueAt,
                    null,
                    completed ? TaskStatus.DONE : TaskStatus.OPEN,
                    sortOrder);
        }
    }

    enum TaskStatus {
        OPEN, IN_PROGRESS, DONE, WAIVED
    }

    enum Transition {
        INSPECTED,
        READINESS_EDITED,
        PROFILE_UPDATED,
        PREFILL_READY,
        PREFILL_ACCEPTED,
        WAITING_FOR_PARTNER,
        WAITING_FOR_ALIGNMENT,
        DESTINATION_FINALIZED,
        ITINERARY_APPROVED,
        CONFIRMATION_WITHDRAWN,
        IDEMPOTENT_REPLAY
    }

    record MemberReply(
            ReadinessView view,
            Transition transition,
            PrefillPreview prefillPreview
    ) {
        public MemberReply(ReadinessView view, Transition transition) {
            this(view, transition, null);
        }
    }

    record ReadinessView(
            UUID roomId,
            long revision,
            long planningInputVersion,
            String factsHash,
            UUID finalDestinationCityId,
            UUID approvedItineraryId,
            Map<UUID, Map<String, String>> profiles,
            List<AnchorView> anchors,
            List<TaskView> tasks,
            List<ConfirmationView> confirmations
    ) {}

    record AnchorView(
            UUID id,
            AnchorKind kind,
            AnchorStatus status,
            String title,
            OffsetDateTime startsAt,
            OffsetDateTime endsAt,
            String location,
            String bookingReference,
            OffsetDateTime remindAt,
            String notes,
            Map<String, String> details,
            AnchorSource source,
            UUID createdByMemberId,
            UUID updatedByMemberId,
            long version,
            Instant updatedAt
    ) {}

    record TaskView(
            UUID id,
            String title,
            String notes,
            UUID assigneeMemberId,
            OffsetDateTime dueAt,
            UUID anchorId,
            TaskStatus status,
            Integer sortOrder,
            boolean deleted,
            UUID createdByMemberId,
            UUID updatedByMemberId,
            long version,
            Instant updatedAt
    ) {
        public boolean completed() {
            return status == TaskStatus.DONE || status == TaskStatus.WAIVED;
        }
    }

    record ConfirmationView(
            UUID memberId,
            String targetKind,
            String targetId,
            long targetRevision,
            String targetFingerprint
    ) {}

    record PrefillPreview(
            UUID id,
            String proof,
            List<AnchorInput> anchors,
            OffsetDateTime expiresAt
    ) {}

    record PlanningRequest(UUID roomId, UUID requestedCityId) {}

    record ConfirmedPlanningFacts(
            UUID roomId,
            UUID finalDestinationCityId,
            long planningInputVersion,
            String factsHash,
            Map<UUID, Map<String, String>> memberConstraints,
            List<ConfirmedAnchor> anchors
    ) {}

    record ConfirmedAnchor(
            UUID id,
            AnchorKind kind,
            String title,
            OffsetDateTime startsAt,
            OffsetDateTime endsAt,
            String location,
            Map<String, String> details
    ) {}
}
