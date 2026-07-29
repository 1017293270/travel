package com.nextstop.readiness;

import com.nextstop.common.Hashing;
import com.nextstop.itinerary.ItineraryRepository;
import com.nextstop.itinerary.ItineraryStatus;
import com.nextstop.itinerary.ItineraryVersion;
import com.nextstop.room.TripMember;
import com.nextstop.room.TripRoom;
import com.nextstop.room.TripRoomRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static com.nextstop.readiness.TripReadiness.*;

@Service
@Transactional
class JpaTripReadiness implements TripReadiness {
    private static final String DESTINATION = "DESTINATION";
    private static final String ITINERARY = "ITINERARY";
    private static final Set<String> PUBLIC_PLANNING_DETAIL_KEYS = Set.of(
            "carrier", "transportMode", "terminal", "station", "venue");
    private static final String EMPTY_FACTS_HASH = Hashing.sha256(
            "destination=null;profile=;anchors=");

    private final TripRoomRepository rooms;
    private final ReadinessStateRepository states;
    private final ReadinessConfirmationRepository confirmations;
    private final ReadinessProfileRepository profiles;
    private final ReadinessAnchorRepository anchors;
    private final ReadinessTaskRepository tasks;
    private final ReadinessCommandRepository commands;
    private final ReadinessAuditRepository audit;
    private final ItineraryRepository itineraries;

    JpaTripReadiness(
            TripRoomRepository rooms,
            ReadinessStateRepository states,
            ReadinessConfirmationRepository confirmations,
            ReadinessProfileRepository profiles,
            ReadinessAnchorRepository anchors,
            ReadinessTaskRepository tasks,
            ReadinessCommandRepository commands,
            ReadinessAuditRepository audit,
            ItineraryRepository itineraries
    ) {
        this.rooms = rooms;
        this.states = states;
        this.confirmations = confirmations;
        this.profiles = profiles;
        this.anchors = anchors;
        this.tasks = tasks;
        this.commands = commands;
        this.audit = audit;
        this.itineraries = itineraries;
    }

    @Override
    public MemberReply exchange(MemberRequest request) {
        if (request instanceof Inspect inspect) {
            TripRoom room = loadRoom(inspect.room());
            requireMember(room, inspect.actor());
            ReadinessState state = loadOrCreateState(room.getId());
            return new MemberReply(view(state), Transition.INSPECTED);
        }
        if (request instanceof Act act) {
            TripRoom room = loadRoom(act.room());
            TripMember member = requireMember(room, act.actor());
            ReadinessState state = loadOrCreateState(room.getId());
            if (act.commandId() == null) {
                throw new IllegalArgumentException("command id is required");
            }
            String payloadHash = Hashing.sha256(act.intent().toString());
            var replay = commands.findByReadinessIdAndCommandId(
                    state.getId(), act.commandId());
            if (replay.isPresent()) {
                if (!replay.get().getPayloadHash().equals(payloadHash)) {
                    throw ReadinessFault.of(
                            ReadinessFault.Code.IDEMPOTENCY_CONFLICT,
                            409,
                            "Command id was already used for another payload.");
                }
                return new MemberReply(view(state), Transition.IDEMPOTENT_REPLAY);
            }
            if (state.getRevision() != act.expectedRevision()) {
                throw ReadinessFault.staleRevision(state.getRevision());
            }
            MemberReply result;
            if (act.intent() instanceof SetConfirmation confirmation
                    && confirmation.target() instanceof DestinationDecision destination) {
                result = decideDestination(
                        room, member, state, destination, confirmation.confirmed());
            } else if (act.intent() instanceof SetConfirmation confirmation
                    && confirmation.target() instanceof ItineraryDecision itinerary) {
                result = decideItinerary(
                        room, member, state, itinerary, confirmation.confirmed());
            } else if (act.intent() instanceof UpdateProfile updateProfile) {
                result = updateProfile(member, state, updateProfile);
            } else if (act.intent() instanceof AcceptOrderPrefill acceptedPrefill) {
                result = acceptOrderPrefill(member, state, acceptedPrefill);
            } else if (act.intent() instanceof EditReadiness editReadiness) {
                result = editReadiness(room, member, state, editReadiness.edits());
            } else {
                throw new UnsupportedOperationException(
                        "readiness intent is not implemented yet");
            }
            commands.save(new ReadinessCommand(
                    state.getId(),
                    act.commandId(),
                    payloadHash,
                    result.view().revision(),
                    result.transition()));
            audit.save(auditEntry(
                    state,
                    member,
                    act.intent(),
                    result));
            return result;
        }
        throw new IllegalArgumentException("unsupported readiness request");
    }

    private ReadinessAudit auditEntry(
            ReadinessState state,
            TripMember member,
            Intent intent,
            MemberReply result
    ) {
        String targetType = intent.getClass().getSimpleName();
        String targetId = null;
        if (intent instanceof SetConfirmation confirmation) {
            if (confirmation.target() instanceof DestinationDecision destination) {
                targetId = destination.cityId().toString();
            } else if (confirmation.target() instanceof ItineraryDecision itinerary) {
                targetId = itinerary.draftId().toString();
            }
        } else if (intent instanceof AcceptOrderPrefill accepted) {
            targetId = accepted.previewId().toString();
        } else if (intent instanceof UpdateProfile) {
            targetId = member.getId().toString();
        }
        return new ReadinessAudit(
                state.getId(),
                member.getId(),
                result.transition().name(),
                targetType,
                targetId,
                Map.of(
                        "revision", result.view().revision(),
                        "planningInputVersion",
                        result.view().planningInputVersion()));
    }

    @Override
    @Transactional(readOnly = true)
    public ConfirmedPlanningFacts confirmedForPlanning(PlanningRequest request) {
        if (request == null || request.roomId() == null || request.requestedCityId() == null) {
            throw ReadinessFault.of(
                    ReadinessFault.Code.VALIDATION_FAILED,
                    400,
                    "Room and requested destination are required.");
        }
        ReadinessState state = states.findByRoomId(request.roomId())
                .orElseThrow(() -> ReadinessFault.of(
                        ReadinessFault.Code.DESTINATION_NOT_FINAL,
                        409,
                        "The destination has not been confirmed by both members."));
        if (state.getFinalDestinationCityId() == null) {
            throw ReadinessFault.of(
                    ReadinessFault.Code.DESTINATION_NOT_FINAL,
                    409,
                    "The destination has not been confirmed by both members.");
        }
        if (!state.getFinalDestinationCityId().equals(request.requestedCityId())) {
            throw ReadinessFault.of(
                    ReadinessFault.Code.DESTINATION_MISMATCH,
                    409,
                    "The requested destination is not the confirmed destination.");
        }

        Map<UUID, Map<String, String>> constraints =
                profiles.findAllByReadinessId(state.getId()).stream()
                        .sorted(Comparator.comparing(profile ->
                                profile.getMemberId().toString()))
                        .collect(Collectors.toMap(
                                ReadinessProfile::getMemberId,
                                ReadinessProfile::getConstraints,
                                (left, right) -> right,
                                java.util.LinkedHashMap::new));
        List<ConfirmedAnchor> confirmedAnchors =
                anchors.findAllByReadinessId(state.getId()).stream()
                        .filter(anchor -> anchor.getStatus() == AnchorStatus.CONFIRMED)
                        .sorted(Comparator.comparing(anchor -> anchor.getId().toString()))
                        .map(anchor -> new ConfirmedAnchor(
                                anchor.getId(),
                                anchor.getKind(),
                                anchor.getTitle(),
                                anchor.getStartsAt(),
                                anchor.getEndsAt(),
                                anchor.getLocation(),
                                safePlanningDetails(anchor.getDetails())))
                        .toList();
        return new ConfirmedPlanningFacts(
                state.getRoomId(),
                state.getFinalDestinationCityId(),
                state.getPlanningInputVersion(),
                state.getFactsHash(),
                constraints,
                confirmedAnchors);
    }

    private Map<String, String> safePlanningDetails(Map<String, String> details) {
        return details.entrySet().stream()
                .filter(entry -> PUBLIC_PLANNING_DETAIL_KEYS.contains(entry.getKey()))
                .sorted(Map.Entry.comparingByKey())
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        Map.Entry::getValue,
                        (left, right) -> right,
                        java.util.LinkedHashMap::new));
    }

    private MemberReply decideDestination(
            TripRoom room,
            TripMember member,
            ReadinessState state,
            DestinationDecision destination,
            boolean confirmed
    ) {
        if (!confirmed) {
            confirmations.deleteByReadinessIdAndMemberIdAndTargetKind(
                    state.getId(), member.getId(), DESTINATION);
            state.advanceRevision();
            return new MemberReply(view(state), Transition.CONFIRMATION_WITHDRAWN);
        }

        ReadinessConfirmation memberChoice = confirmations
                .findByReadinessIdAndMemberIdAndTargetKind(
                        state.getId(), member.getId(), DESTINATION)
                .orElseGet(() -> new ReadinessConfirmation(
                        state.getId(),
                        member.getId(),
                        DESTINATION,
                        destination.cityId().toString(),
                        destination.matchRound(),
                        destination.matchFingerprint()));
        memberChoice.updateTarget(
                destination.cityId().toString(),
                destination.matchRound(),
                destination.matchFingerprint());
        confirmations.save(memberChoice);
        state.advanceRevision();

        List<ReadinessConfirmation> choices = confirmations
                .findAllByReadinessId(state.getId()).stream()
                .filter(choice -> DESTINATION.equals(choice.getTargetKind()))
                .toList();
        long alignedMembers = choices.stream()
                .filter(choice -> destination.cityId().toString().equals(choice.getTargetId()))
                .filter(choice -> destination.matchRound() == choice.getTargetRevision())
                .filter(choice -> destination.matchFingerprint().equals(choice.getTargetFingerprint()))
                .map(ReadinessConfirmation::getMemberId)
                .distinct()
                .count();
        Transition transition;
        if (room.getMembers().size() >= 2 && alignedMembers >= 2) {
            boolean changed = !state.hasFinalDestination(
                    destination.cityId(),
                    destination.matchRound(),
                    destination.matchFingerprint());
            state.finalizeDestination(
                    destination.cityId(),
                    destination.matchRound(),
                    destination.matchFingerprint());
            if (changed) {
                refreshPlanningFacts(state);
            }
            transition = Transition.DESTINATION_FINALIZED;
        } else if (choices.size() >= 2) {
            transition = Transition.WAITING_FOR_ALIGNMENT;
        } else {
            transition = Transition.WAITING_FOR_PARTNER;
        }
        states.save(state);
        return new MemberReply(view(state), transition);
    }

    private MemberReply updateProfile(
            TripMember member,
            ReadinessState state,
            UpdateProfile update
    ) {
        ReadinessProfile profile = profiles.findByReadinessIdAndMemberId(
                        state.getId(), member.getId())
                .orElseGet(() -> new ReadinessProfile(
                        state.getId(), member.getId(), update.constraints()));
        profile.update(member.getId(), update.constraints());
        profiles.saveAndFlush(profile);
        refreshPlanningFacts(state);
        state.advanceRevision();
        return new MemberReply(view(state), Transition.PROFILE_UPDATED);
    }

    private MemberReply decideItinerary(
            TripRoom room,
            TripMember member,
            ReadinessState state,
            ItineraryDecision decision,
            boolean confirmed
    ) {
        if (state.getFinalDestinationCityId() == null) {
            throw ReadinessFault.of(
                    ReadinessFault.Code.DESTINATION_NOT_FINAL,
                    409,
                    "Confirm a destination before approving an itinerary.");
        }
        if (!state.getFactsHash().equals(decision.planningFactsHash())) {
            throw ReadinessFault.of(
                    ReadinessFault.Code.STALE_PLANNING_INPUT,
                    409,
                    "The itinerary was generated from outdated planning facts.");
        }
        ItineraryVersion draft = itineraries.findDetailedById(decision.draftId())
                .orElseThrow(() -> ReadinessFault.of(
                        ReadinessFault.Code.ITINERARY_NOT_DRAFT,
                        404,
                        "Itinerary draft was not found."));
        if (!draft.getRoom().getId().equals(room.getId())
                || !draft.getCity().getId().equals(state.getFinalDestinationCityId())
                || draft.getStatus() != ItineraryStatus.AI_DRAFT) {
            throw ReadinessFault.of(
                    ReadinessFault.Code.ITINERARY_NOT_DRAFT,
                    409,
                    "Only a current draft for the confirmed destination can be approved.");
        }
        if (!draft.matchesPlanningFacts(
                state.getPlanningInputVersion(), state.getFactsHash())) {
            throw ReadinessFault.of(
                    ReadinessFault.Code.STALE_PLANNING_INPUT,
                    409,
                    "The itinerary was generated from outdated planning facts.");
        }
        if (decision.draftVersion() != draft.getVersion()) {
            throw ReadinessFault.of(
                    ReadinessFault.Code.STALE_ITINERARY_DRAFT,
                    409,
                    "The itinerary draft changed; review the latest version before approving.");
        }

        if (!confirmed) {
            confirmations.deleteByReadinessIdAndMemberIdAndTargetKind(
                    state.getId(), member.getId(), ITINERARY);
            state.advanceRevision();
            return new MemberReply(view(state), Transition.CONFIRMATION_WITHDRAWN);
        }

        ReadinessConfirmation memberChoice = confirmations
                .findByReadinessIdAndMemberIdAndTargetKind(
                        state.getId(), member.getId(), ITINERARY)
                .orElseGet(() -> new ReadinessConfirmation(
                        state.getId(),
                        member.getId(),
                        ITINERARY,
                        decision.draftId().toString(),
                        decision.draftVersion(),
                        decision.planningFactsHash()));
        memberChoice.updateTarget(
                decision.draftId().toString(),
                decision.draftVersion(),
                decision.planningFactsHash());
        confirmations.save(memberChoice);
        state.advanceRevision();

        List<ReadinessConfirmation> choices = confirmations
                .findAllByReadinessId(state.getId()).stream()
                .filter(choice -> ITINERARY.equals(choice.getTargetKind()))
                .toList();
        long alignedMembers = choices.stream()
                .filter(choice -> decision.draftId().toString().equals(choice.getTargetId()))
                .filter(choice -> decision.draftVersion() == choice.getTargetRevision())
                .filter(choice -> decision.planningFactsHash()
                        .equals(choice.getTargetFingerprint()))
                .map(ReadinessConfirmation::getMemberId)
                .distinct()
                .count();
        Transition transition;
        if (room.getMembers().size() >= 2 && alignedMembers >= 2) {
            state.approveItinerary(decision.draftId());
            transition = Transition.ITINERARY_APPROVED;
        } else if (choices.size() >= 2) {
            transition = Transition.WAITING_FOR_ALIGNMENT;
        } else {
            transition = Transition.WAITING_FOR_PARTNER;
        }
        states.save(state);
        return new MemberReply(view(state), transition);
    }

    private MemberReply editReadiness(
            TripRoom room,
            TripMember member,
            ReadinessState state,
            EditBatch edit
    ) {
        for (AnchorInput input : edit.upsertAnchors()) {
            validateAnchor(input);
            ReadinessAnchor anchor = anchorForUpsert(state, member, input);
            anchor.apply(member.getId(), input);
            anchors.save(anchor);
        }
        for (UUID anchorId : edit.retireAnchorIds()) {
            anchors.findById(anchorId)
                    .filter(anchor -> anchor.getReadinessId().equals(state.getId()))
                    .ifPresent(anchor -> anchor.retire(member.getId()));
        }
        for (TaskInput input : edit.upsertTasks()) {
            validateTask(room, state, input);
            ReadinessTask task = taskForUpsert(state, member, input);
            task.apply(member.getId(), input);
            tasks.save(task);
        }
        for (UUID taskId : edit.deleteTaskIds()) {
            tasks.findById(taskId)
                    .filter(task -> task.getReadinessId().equals(state.getId()))
                    .ifPresent(task -> task.delete(member.getId()));
        }
        for (UUID taskId : edit.restoreTaskIds()) {
            tasks.findById(taskId)
                    .filter(task -> task.getReadinessId().equals(state.getId()))
                    .ifPresent(task -> task.restore(member.getId()));
        }
        anchors.flush();
        tasks.flush();

        if (!edit.upsertAnchors().isEmpty() || !edit.retireAnchorIds().isEmpty()) {
            refreshPlanningFacts(state);
        }
        state.advanceRevision();
        return new MemberReply(view(state), Transition.READINESS_EDITED);
    }

    private MemberReply acceptOrderPrefill(
            TripMember member,
            ReadinessState state,
            AcceptOrderPrefill accepted
    ) {
        if (accepted.previewId() == null
                || accepted.proof() == null
                || accepted.proof().isBlank()
                || accepted.reviewedAnchors() == null
                || accepted.reviewedAnchors().isEmpty()
                || accepted.reviewedAnchors().size() > 10) {
            throw ReadinessFault.of(
                    ReadinessFault.Code.VALIDATION_FAILED,
                    422,
                    "A valid reviewed AI prefill is required.");
        }
        for (AnchorInput input : accepted.reviewedAnchors()) {
            if (input.id() != null) {
                throw ReadinessFault.of(
                        ReadinessFault.Code.VALIDATION_FAILED,
                        422,
                        "AI prefill can only create a new anchor.");
            }
            validateAnchor(input);
            anchors.save(new ReadinessAnchor(
                    state.getId(),
                    member.getId(),
                    input,
                    AnchorSource.PREFILL));
        }
        anchors.flush();
        refreshPlanningFacts(state);
        state.advanceRevision();
        return new MemberReply(view(state), Transition.PREFILL_ACCEPTED);
    }

    private ReadinessAnchor anchorForUpsert(
            ReadinessState state,
            TripMember member,
            AnchorInput input
    ) {
        if (input.id() == null) {
            return new ReadinessAnchor(
                    state.getId(), member.getId(), input, AnchorSource.MANUAL);
        }
        return anchors.findById(input.id())
                .map(found -> {
                    if (!found.getReadinessId().equals(state.getId())) {
                        throw ReadinessFault.of(
                                ReadinessFault.Code.VALIDATION_FAILED,
                                422,
                                "Anchor does not belong to this room.");
                    }
                    return found;
                })
                .orElseGet(() -> new ReadinessAnchor(
                        state.getId(), member.getId(), input, AnchorSource.MANUAL));
    }

    private ReadinessTask taskForUpsert(
            ReadinessState state,
            TripMember member,
            TaskInput input
    ) {
        if (input.id() == null) {
            return new ReadinessTask(state.getId(), member.getId(), input);
        }
        return tasks.findById(input.id())
                .map(found -> {
                    if (!found.getReadinessId().equals(state.getId())) {
                        throw ReadinessFault.of(
                                ReadinessFault.Code.VALIDATION_FAILED,
                                422,
                                "Task does not belong to this room.");
                    }
                    return found;
                })
                .orElseGet(() -> new ReadinessTask(
                        state.getId(), member.getId(), input));
    }

    private void validateAnchor(AnchorInput input) {
        if (input == null || input.title() == null || input.title().isBlank()) {
            throw ReadinessFault.of(
                    ReadinessFault.Code.VALIDATION_FAILED,
                    422,
                    "Anchor title is required.");
        }
        if (input.startsAt() != null
                && input.endsAt() != null
                && input.endsAt().isBefore(input.startsAt())) {
            throw ReadinessFault.of(
                    ReadinessFault.Code.VALIDATION_FAILED,
                    422,
                    "Anchor end time cannot be before its start time.");
        }
    }

    private void validateTask(
            TripRoom room,
            ReadinessState state,
            TaskInput input
    ) {
        if (input == null || input.title() == null || input.title().isBlank()) {
            throw ReadinessFault.of(
                    ReadinessFault.Code.VALIDATION_FAILED,
                    422,
                    "Task title is required.");
        }
        if (input.assigneeMemberId() != null
                && room.getMembers().stream().noneMatch(member ->
                member.getId().equals(input.assigneeMemberId()))) {
            throw ReadinessFault.of(
                    ReadinessFault.Code.VALIDATION_FAILED,
                    422,
                    "Task assignee must be a member of this room.");
        }
        if (input.anchorId() != null
                && anchors.findById(input.anchorId())
                .filter(anchor -> anchor.getReadinessId().equals(state.getId()))
                .isEmpty()) {
            throw ReadinessFault.of(
                    ReadinessFault.Code.VALIDATION_FAILED,
                    422,
                    "Task anchor must belong to this room.");
        }
    }

    private void refreshPlanningFacts(ReadinessState state) {
        String nextFactsHash = calculateFactsHash(state);
        if (!nextFactsHash.equals(state.getFactsHash())) {
            confirmations.deleteByReadinessIdAndTargetKind(state.getId(), ITINERARY);
            itineraries.findByRoomIdAndStatus(
                            state.getRoomId(), ItineraryStatus.ACTIVE)
                    .forEach(ItineraryVersion::markPlanningFactsStale);
            state.changePlanningFacts(nextFactsHash);
            states.save(state);
        }
    }

    private String calculateFactsHash(ReadinessState state) {
        String profile = profiles.findAllByReadinessId(state.getId()).stream()
                .sorted(Comparator.comparing(profileEntry ->
                        profileEntry.getMemberId().toString()))
                .map(profileEntry -> profileEntry.getMemberId() + ":"
                        + profileEntry.getConstraints().entrySet().stream()
                        .sorted(Map.Entry.comparingByKey())
                        .map(entry -> entry.getKey() + "=" + entry.getValue())
                        .collect(Collectors.joining(",")))
                .collect(Collectors.joining("|"));
        String confirmedAnchors = anchors.findAllByReadinessId(state.getId()).stream()
                .filter(anchor -> anchor.getStatus() == AnchorStatus.CONFIRMED)
                .sorted(Comparator.comparing(anchor -> anchor.getId().toString()))
                .map(this::canonicalAnchor)
                .collect(Collectors.joining("|"));
        return Hashing.sha256(
                "destination=" + state.getFinalDestinationCityId()
                        + ";profile=" + profile
                        + ";anchors=" + confirmedAnchors);
    }

    private String canonicalAnchor(ReadinessAnchor anchor) {
        String details = anchor.getDetails().entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> entry.getKey() + "=" + entry.getValue())
                .collect(Collectors.joining(","));
        return String.join("~",
                anchor.getId().toString(),
                anchor.getKind().name(),
                String.valueOf(anchor.getTitle()),
                String.valueOf(anchor.getStartsAt()),
                String.valueOf(anchor.getEndsAt()),
                String.valueOf(anchor.getLocation()),
                String.valueOf(anchor.getBookingReference()),
                String.valueOf(anchor.getNotes()),
                details);
    }

    private TripRoom loadRoom(RoomCode roomCode) {
        return rooms.findLockedByCode(roomCode.value())
                .orElseThrow(() -> ReadinessFault.of(
                        ReadinessFault.Code.ROOM_NOT_FOUND,
                        404,
                        "Room not found."));
    }

    private TripMember requireMember(TripRoom room, AuthenticatedActor actor) {
        return room.getMembers().stream()
                .filter(member -> member.getSession().getId().equals(actor.sessionId()))
                .findFirst()
                .orElseThrow(() -> ReadinessFault.of(
                        ReadinessFault.Code.NOT_MEMBER,
                        404,
                        "Room not found."));
    }

    private ReadinessState loadOrCreateState(UUID roomId) {
        return states.findLockedByRoomId(roomId)
                .orElseGet(() -> states.saveAndFlush(
                        new ReadinessState(roomId, EMPTY_FACTS_HASH)));
    }

    private ReadinessView view(ReadinessState state) {
        List<ConfirmationView> confirmationViews = confirmations
                .findAllByReadinessId(state.getId()).stream()
                .sorted(Comparator.comparing(confirmation -> confirmation.getMemberId().toString()))
                .map(confirmation -> new ConfirmationView(
                        confirmation.getMemberId(),
                        confirmation.getTargetKind(),
                        confirmation.getTargetId(),
                        confirmation.getTargetRevision(),
                        confirmation.getTargetFingerprint()))
                .toList();
        Map<UUID, Map<String, String>> memberProfiles =
                profiles.findAllByReadinessId(state.getId()).stream()
                        .sorted(Comparator.comparing(profileEntry ->
                                profileEntry.getMemberId().toString()))
                        .collect(Collectors.toMap(
                                ReadinessProfile::getMemberId,
                                ReadinessProfile::getConstraints,
                                (left, right) -> right,
                                java.util.LinkedHashMap::new));
        List<AnchorView> anchorViews = anchors.findAllByReadinessId(state.getId()).stream()
                .filter(anchor -> anchor.getStatus() != AnchorStatus.CANCELLED)
                .sorted(Comparator.comparing(anchor -> anchor.getId().toString()))
                .map(anchor -> new AnchorView(
                        anchor.getId(),
                        anchor.getKind(),
                        anchor.getStatus(),
                        anchor.getTitle(),
                        anchor.getStartsAt(),
                        anchor.getEndsAt(),
                        anchor.getLocation(),
                        anchor.getBookingReference(),
                        anchor.getRemindAt(),
                        anchor.getNotes(),
                        anchor.getDetails(),
                        anchor.getSource(),
                        anchor.getCreatedByMemberId(),
                        anchor.getUpdatedByMemberId(),
                        anchor.getVersion(),
                        anchor.getUpdatedAt()))
                .toList();
        List<TaskView> taskViews = tasks.findAllByReadinessId(state.getId()).stream()
                .sorted(Comparator.comparingInt(ReadinessTask::getSortOrder)
                        .thenComparing(task -> task.getId().toString()))
                .map(task -> new TaskView(
                        task.getId(),
                        task.getTitle(),
                        task.getNotes(),
                        task.getAssigneeMemberId(),
                        task.getDueAt(),
                        task.getAnchorId(),
                        task.getStatus(),
                        task.getSortOrder(),
                        task.isDeleted(),
                        task.getCreatedByMemberId(),
                        task.getUpdatedByMemberId(),
                        task.getVersion(),
                        task.getUpdatedAt()))
                .toList();
        return new ReadinessView(
                state.getRoomId(),
                state.getRevision(),
                state.getPlanningInputVersion(),
                state.getFactsHash(),
                state.getFinalDestinationCityId(),
                state.getApprovedItineraryId(),
                memberProfiles,
                anchorViews,
                taskViews,
                confirmationViews);
    }
}
