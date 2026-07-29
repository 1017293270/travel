package com.nextstop.readiness;

import com.nextstop.auth.SessionService;
import com.nextstop.auth.UserSession;
import com.nextstop.catalog.CityRepository;
import com.nextstop.common.ApiResponse;
import com.nextstop.itinerary.ItineraryRepository;
import com.nextstop.itinerary.ItineraryStatus;
import com.nextstop.itinerary.ItineraryVersion;
import com.nextstop.room.RoomDtos;
import com.nextstop.room.RoomEventHub;
import com.nextstop.room.RoomService;
import com.nextstop.vote.VoteService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import static com.nextstop.readiness.TripReadiness.*;

@RestController
@RequestMapping("/api/v1/rooms/{code}")
public class ReadinessController {
    private static final String LIST_SEPARATOR = "\u001f";

    private final TripReadiness readiness;
    private final RoomService rooms;
    private final SessionService sessions;
    private final CityRepository cities;
    private final ItineraryRepository itineraries;
    private final OrderPrefillService prefill;
    private final RoomEventHub events;
    private final ItineraryApprovalCoordinator approvals;
    private final VoteService votes;

    public ReadinessController(
            TripReadiness readiness,
            RoomService rooms,
            SessionService sessions,
            CityRepository cities,
            ItineraryRepository itineraries,
            OrderPrefillService prefill,
            RoomEventHub events,
            ItineraryApprovalCoordinator approvals,
            VoteService votes
    ) {
        this.readiness = readiness;
        this.rooms = rooms;
        this.sessions = sessions;
        this.cities = cities;
        this.itineraries = itineraries;
        this.prefill = prefill;
        this.events = events;
        this.approvals = approvals;
        this.votes = votes;
    }

    @GetMapping("/readiness")
    ApiResponse<ReadinessDtos.Snapshot> get(
            @PathVariable String code,
            HttpServletRequest request
    ) {
        UserSession session = sessions.current(request);
        return ApiResponse.of(snapshot(code, session, inspect(code, session)));
    }

    @PutMapping("/destination-choice")
    ApiResponse<ReadinessDtos.Snapshot> chooseDestination(
            @PathVariable String code,
            @Valid @RequestBody ReadinessDtos.DestinationChoiceRequest input,
            HttpServletRequest request
    ) {
        UserSession session = sessions.current(request);
        VoteService.RevealedDestination destination =
                votes.requireRevealedDestination(
                        code,
                        session,
                        input.cityId(),
                        input.matchRound(),
                        input.matchFingerprint());
        MemberReply reply = act(
                code,
                session,
                input.expectedRevision(),
                input.commandId(),
                new SetConfirmation(
                        new DestinationDecision(
                                destination.cityId(),
                                destination.matchRound(),
                                destination.matchFingerprint()),
                        input.confirmed()));
        publish(code, "readiness", "match", "itineraries");
        return ApiResponse.of(snapshot(code, session, reply));
    }

    @PatchMapping("/readiness/profile")
    ApiResponse<ReadinessDtos.Snapshot> profile(
            @PathVariable String code,
            @Valid @RequestBody ReadinessDtos.ProfileRequest input,
            HttpServletRequest request
    ) {
        UserSession session = sessions.current(request);
        Map<String, String> constraints = new LinkedHashMap<>();
        put(constraints, "earliestStartTime", input.earliestStartTime());
        put(constraints, "latestEndTime", input.latestEndTime());
        put(constraints, "walkingTolerance", input.walkingTolerance());
        putList(constraints, "transportPreferences", input.transportPreferences());
        putList(constraints, "dietaryNeeds", input.dietaryNeeds());
        putList(constraints, "accessibilityNeeds", input.accessibilityNeeds());
        put(constraints, "notes", input.notes());
        MemberReply reply = act(
                code,
                session,
                input.expectedRevision(),
                input.commandId(),
                new UpdateProfile(constraints));
        publish(code, "readiness", "itineraries");
        return ApiResponse.of(snapshot(code, session, reply));
    }

    @PostMapping("/readiness/anchors")
    ApiResponse<ReadinessDtos.Snapshot> createAnchor(
            @PathVariable String code,
            @Valid @RequestBody ReadinessDtos.AnchorRequest input,
            HttpServletRequest request
    ) {
        return upsertAnchor(code, null, input, request);
    }

    @PatchMapping("/readiness/anchors/{anchorId}")
    ApiResponse<ReadinessDtos.Snapshot> updateAnchor(
            @PathVariable String code,
            @PathVariable UUID anchorId,
            @Valid @RequestBody ReadinessDtos.AnchorRequest input,
            HttpServletRequest request
    ) {
        return upsertAnchor(code, anchorId, input, request);
    }

    @DeleteMapping("/readiness/anchors/{anchorId}")
    ApiResponse<ReadinessDtos.Snapshot> deleteAnchor(
            @PathVariable String code,
            @PathVariable UUID anchorId,
            @Valid @RequestBody ReadinessDtos.DeleteRequest input,
            HttpServletRequest request
    ) {
        UserSession session = sessions.current(request);
        MemberReply reply = act(
                code,
                session,
                input.expectedRevision(),
                input.commandId(),
                new EditReadiness(new EditBatch(
                        List.of(), Set.of(anchorId), List.of(), Set.of(), Set.of())));
        publish(code, "readiness", "itineraries");
        return ApiResponse.of(snapshot(code, session, reply));
    }

    @PostMapping("/readiness/tasks")
    ApiResponse<ReadinessDtos.Snapshot> createTask(
            @PathVariable String code,
            @Valid @RequestBody ReadinessDtos.TaskRequest input,
            HttpServletRequest request
    ) {
        return upsertTask(code, null, input, request);
    }

    @PatchMapping("/readiness/tasks/{taskId}")
    ApiResponse<ReadinessDtos.Snapshot> updateTask(
            @PathVariable String code,
            @PathVariable UUID taskId,
            @Valid @RequestBody ReadinessDtos.TaskRequest input,
            HttpServletRequest request
    ) {
        return upsertTask(code, taskId, input, request);
    }

    @DeleteMapping("/readiness/tasks/{taskId}")
    ApiResponse<ReadinessDtos.Snapshot> deleteTask(
            @PathVariable String code,
            @PathVariable UUID taskId,
            @Valid @RequestBody ReadinessDtos.DeleteRequest input,
            HttpServletRequest request
    ) {
        UserSession session = sessions.current(request);
        MemberReply reply = act(
                code,
                session,
                input.expectedRevision(),
                input.commandId(),
                new EditReadiness(new EditBatch(
                        List.of(), Set.of(), List.of(), Set.of(taskId), Set.of())));
        publish(code, "readiness");
        return ApiResponse.of(snapshot(code, session, reply));
    }

    @PostMapping("/readiness/tasks/{taskId}/restore")
    ApiResponse<ReadinessDtos.Snapshot> restoreTask(
            @PathVariable String code,
            @PathVariable UUID taskId,
            @Valid @RequestBody ReadinessDtos.RestoreRequest input,
            HttpServletRequest request
    ) {
        UserSession session = sessions.current(request);
        MemberReply reply = act(
                code,
                session,
                input.expectedRevision(),
                input.commandId(),
                new EditReadiness(new EditBatch(
                        List.of(), Set.of(), List.of(), Set.of(), Set.of(taskId))));
        publish(code, "readiness");
        return ApiResponse.of(snapshot(code, session, reply));
    }

    @PostMapping("/readiness/prefill")
    ApiResponse<ReadinessDtos.PrefillDto> prefill(
            @PathVariable String code,
            @Valid @RequestBody ReadinessDtos.PrefillRequest input,
            HttpServletRequest request
    ) {
        UserSession session = sessions.current(request);
        rooms.requireMember(rooms.requireRoom(code), session);
        OrderPrefillService.Preview preview = prefill.prefill(
                prefillScope(code, session), input.orderText());
        return ApiResponse.of(new ReadinessDtos.PrefillDto(
                preview.id(),
                "READY",
                preview.input(),
                preview.confidence(),
                preview.warnings(),
                preview.proof(),
                null));
    }

    @PutMapping("/itineraries/{draftId}/approval")
    ApiResponse<ReadinessDtos.Snapshot> approveItinerary(
            @PathVariable String code,
            @PathVariable UUID draftId,
            @Valid @RequestBody ReadinessDtos.ApprovalRequest input,
            HttpServletRequest request
    ) {
        UserSession session = sessions.current(request);
        MemberReply reply = approvals.approve(
                code,
                session,
                draftId,
                input);
        publish(code, "readiness", "itineraries");
        return ApiResponse.of(snapshot(code, session, reply));
    }

    @GetMapping(
            value = "/readiness/calendar.ics",
            produces = "text/calendar;charset=UTF-8"
    )
    ResponseEntity<byte[]> calendar(
            @PathVariable String code,
            HttpServletRequest request
    ) {
        UserSession session = sessions.current(request);
        ReadinessDtos.Snapshot snapshot = snapshot(code, session, inspect(code, session));
        byte[] body = calendar(snapshot).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/calendar;charset=UTF-8"))
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + normalize(code) + "-readiness.ics\"")
                .contentLength(body.length)
                .body(body);
    }

    private ApiResponse<ReadinessDtos.Snapshot> upsertAnchor(
            String code,
            UUID anchorId,
            ReadinessDtos.AnchorRequest input,
            HttpServletRequest request
    ) {
        UserSession session = sessions.current(request);
        AnchorInput reviewedAnchor = anchorInput(anchorId, input);
        boolean hasPrefillTicket = input.prefillTicketId() != null
                || (input.prefillProof() != null
                && !input.prefillProof().isBlank());
        if (hasPrefillTicket && (anchorId != null
                || input.prefillTicketId() == null
                || input.prefillProof() == null
                || input.prefillProof().isBlank())) {
            throw ReadinessFault.of(
                    ReadinessFault.Code.VALIDATION_FAILED,
                    422,
                    "AI prefill ticket and proof are required for a new anchor.");
        }
        Intent intent;
        if (hasPrefillTicket) {
            prefill.verifyTicket(
                    prefillScope(code, session),
                    input.prefillTicketId(),
                    input.prefillProof());
            intent = new AcceptOrderPrefill(
                    input.prefillTicketId(),
                    input.prefillProof(),
                    List.of(reviewedAnchor));
        } else {
            intent = new EditReadiness(new EditBatch(
                    List.of(reviewedAnchor),
                    Set.of(),
                    List.of(),
                    Set.of(),
                    Set.of()));
        }
        MemberReply reply = act(
                code,
                session,
                input.expectedRevision(),
                input.commandId(),
                intent);
        if (hasPrefillTicket) {
            prefill.consumeTicket(input.prefillTicketId());
        }
        publish(code, "readiness", "itineraries");
        return ApiResponse.of(snapshot(code, session, reply));
    }

    private ApiResponse<ReadinessDtos.Snapshot> upsertTask(
            String code,
            UUID taskId,
            ReadinessDtos.TaskRequest input,
            HttpServletRequest request
    ) {
        UserSession session = sessions.current(request);
        MemberReply current = inspect(code, session);
        int position = current.view().tasks().stream()
                .filter(task -> taskId != null && task.id().equals(taskId))
                .map(TaskView::sortOrder)
                .findFirst()
                .orElseGet(() -> current.view().tasks().stream()
                        .map(TaskView::sortOrder)
                        .max(Integer::compareTo)
                        .orElse(-1) + 1);
        MemberReply reply = act(
                code,
                session,
                input.expectedRevision(),
                input.commandId(),
                new EditReadiness(new EditBatch(
                        List.of(),
                        Set.of(),
                        List.of(new TaskInput(
                                taskId,
                                input.title().trim(),
                                input.notes(),
                                input.assigneeMemberId(),
                                input.dueAt(),
                                input.anchorId(),
                                input.status(),
                                position)),
                        Set.of(),
                        Set.of())));
        publish(code, "readiness");
        return ApiResponse.of(snapshot(code, session, reply));
    }

    private MemberReply inspect(String code, UserSession session) {
        return readiness.exchange(new Inspect(
                new RoomCode(normalize(code)),
                new AuthenticatedActor(session.getId())));
    }

    private MemberReply act(
            String code,
            UserSession session,
            long expectedRevision,
            UUID commandId,
            Intent intent
    ) {
        return readiness.exchange(new Act(
                new RoomCode(normalize(code)),
                new AuthenticatedActor(session.getId()),
                expectedRevision,
                commandId,
                intent));
    }

    private ReadinessDtos.Snapshot snapshot(
            String code,
            UserSession session,
            MemberReply reply
    ) {
        ReadinessView view = reply.view();
        RoomDtos.RoomDto room = rooms.get(code, session);
        List<ReadinessDtos.MemberDto> members = room.members().stream()
                .map(member -> new ReadinessDtos.MemberDto(
                        member.id(),
                        member.displayName(),
                        member.color(),
                        member.avatarUrl(),
                        member.id().equals(room.currentMemberId())))
                .toList();
        ReadinessDtos.DestinationDto destination =
                destination(view, room.currentMemberId(), members);
        List<ReadinessDtos.ConstraintDto> constraints = view.profiles().entrySet()
                .stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> constraint(entry.getKey(), entry.getValue()))
                .toList();
        List<ReadinessDtos.AnchorDto> anchors = view.anchors().stream()
                .map(anchor -> new ReadinessDtos.AnchorDto(
                        anchor.id(),
                        anchor.kind().name(),
                        anchor.title(),
                        anchor.startsAt(),
                        anchor.endsAt(),
                        anchor.location(),
                        anchor.bookingReference(),
                        anchor.remindAt(),
                        anchor.notes(),
                        new LinkedHashMap<>(anchor.details()),
                        anchor.source() == AnchorSource.PREFILL
                                ? "PREFILL" : "MANUAL",
                        anchor.status().name(),
                        anchor.createdByMemberId(),
                        anchor.updatedByMemberId(),
                        anchor.version(),
                        anchor.updatedAt()))
                .toList();
        List<ReadinessDtos.TaskDto> tasks = view.tasks().stream()
                .filter(task -> !task.deleted())
                .map(task -> new ReadinessDtos.TaskDto(
                        task.id(),
                        task.title(),
                        task.status().name(),
                        task.assigneeMemberId(),
                        task.dueAt(),
                        task.anchorId(),
                        task.sortOrder(),
                        task.version(),
                        task.updatedByMemberId(),
                        task.notes()))
                .toList();
        ReadinessDtos.ItineraryApprovalDto approval =
                itineraryApproval(view, members);
        return new ReadinessDtos.Snapshot(
                normalize(code),
                view.revision(),
                view.planningInputVersion(),
                view.factsHash(),
                members,
                destination,
                constraints,
                anchors,
                tasks,
                approval,
                "/api/v1/rooms/" + normalize(code) + "/readiness/calendar.ics");
    }

    private ReadinessDtos.DestinationDto destination(
            ReadinessView view,
            UUID currentMemberId,
            List<ReadinessDtos.MemberDto> members
    ) {
        List<ConfirmationView> choices = view.confirmations().stream()
                .filter(value -> "DESTINATION".equals(value.targetKind()))
                .toList();
        ConfirmationView currentChoice = choices.stream()
                .filter(value -> value.memberId().equals(currentMemberId))
                .findFirst()
                .orElse(null);
        UUID cityId = view.finalDestinationCityId();
        if (cityId == null && currentChoice != null) {
            cityId = parseUuid(currentChoice.targetId());
        }
        UUID selectedCityId = cityId;
        ConfirmationView referenceChoice = cityId == null
                ? null
                : choices.stream()
                        .filter(choice -> selectedCityId.toString()
                                .equals(choice.targetId()))
                        .findFirst()
                        .orElse(currentChoice);
        String cityName = cityId == null
                ? null
                : cities.findById(cityId).map(value -> value.getName()).orElse(null);
        Integer round = referenceChoice == null
                ? null : Math.toIntExact(referenceChoice.targetRevision());
        String fingerprint =
                referenceChoice == null ? null : referenceChoice.targetFingerprint();
        List<ReadinessDtos.ConfirmationDto> confirmations = members.stream()
                .map(member -> {
                    ConfirmationView choice = choices.stream()
                            .filter(value -> value.memberId().equals(member.id()))
                            .findFirst()
                            .orElse(null);
                    boolean aligned = choice != null
                            && selectedCityId != null
                            && selectedCityId.toString().equals(choice.targetId())
                            && Objects.equals(
                                    round,
                                    Math.toIntExact(choice.targetRevision()))
                            && Objects.equals(
                                    fingerprint, choice.targetFingerprint());
                    return new ReadinessDtos.ConfirmationDto(
                            member.id(),
                            aligned
                                    ? "CONFIRMED"
                                    : choice == null ? "PENDING" : "SUPERSEDED",
                            null);
                })
                .toList();
        return new ReadinessDtos.DestinationDto(
                cityId,
                cityName,
                view.revision(),
                view.finalDestinationCityId() != null,
                round,
                fingerprint,
                confirmations);
    }

    private ReadinessDtos.ItineraryApprovalDto itineraryApproval(
            ReadinessView view,
            List<ReadinessDtos.MemberDto> members
    ) {
        ItineraryVersion draft = itineraries
                .findByRoomIdOrderByCreatedAtDesc(view.roomId())
                .stream()
                .filter(value -> value.getStatus() == ItineraryStatus.AI_DRAFT)
                .findFirst()
                .orElse(null);
        if (draft == null) return null;
        String factsHash = draft.getSourceReadinessFingerprint();
        boolean stale = !draft.matchesPlanningFacts(
                view.planningInputVersion(), view.factsHash());
        List<ConfirmationView> choices = view.confirmations().stream()
                .filter(value -> "ITINERARY".equals(value.targetKind()))
                .toList();
        List<ReadinessDtos.ConfirmationDto> confirmations = members.stream()
                .map(member -> {
                    boolean confirmed = choices.stream().anyMatch(choice ->
                            choice.memberId().equals(member.id())
                                    && draft.getId().toString().equals(choice.targetId())
                                    && draft.getVersion() == choice.targetRevision()
                                    && Objects.equals(
                                            factsHash, choice.targetFingerprint()));
                    return new ReadinessDtos.ConfirmationDto(
                            member.id(),
                            confirmed ? "CONFIRMED" : "PENDING",
                            null);
                })
                .toList();
        return new ReadinessDtos.ItineraryApprovalDto(
                draft.getId(),
                draft.getCity().getName(),
                draft.getVersion(),
                factsHash,
                confirmations,
                draft.getId().equals(view.approvedItineraryId()),
                stale);
    }

    private static ReadinessDtos.ConstraintDto constraint(
            UUID memberId,
            Map<String, String> values
    ) {
        return new ReadinessDtos.ConstraintDto(
                memberId,
                values.get("earliestStartTime"),
                values.get("latestEndTime"),
                values.get("walkingTolerance"),
                split(values.get("transportPreferences")),
                split(values.get("dietaryNeeds")),
                split(values.get("accessibilityNeeds")),
                values.get("notes"),
                null);
    }

    private static AnchorInput anchorInput(
            UUID id,
            ReadinessDtos.AnchorRequest input
    ) {
        Map<String, String> details = new LinkedHashMap<>();
        if (input.details() != null) {
            input.details().forEach((key, value) -> {
                if (value != null) details.put(key, String.valueOf(value));
            });
        }
        return new AnchorInput(
                id,
                input.kind(),
                input.status(),
                input.title().trim(),
                input.startsAt(),
                input.endsAt(),
                input.location(),
                input.reference(),
                input.remindAt(),
                input.notes(),
                details);
    }

    private void publish(String code, String... resources) {
        events.publishAfterCommit(normalize(code), resources);
    }

    private static void put(Map<String, String> values, String key, String value) {
        if (value != null && !value.isBlank()) values.put(key, value.trim());
    }

    private static void putList(
            Map<String, String> values,
            String key,
            List<String> items
    ) {
        if (items == null) return;
        String joined = items.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(value -> !value.isBlank())
                .distinct()
                .collect(java.util.stream.Collectors.joining(LIST_SEPARATOR));
        if (!joined.isBlank()) values.put(key, joined);
    }

    private static List<String> split(String value) {
        if (value == null || value.isBlank()) return List.of();
        return List.of(value.split(LIST_SEPARATOR, -1)).stream()
                .map(String::trim)
                .filter(item -> !item.isBlank())
                .toList();
    }

    private static UUID parseUuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static String normalize(String code) {
        return code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
    }

    private static String prefillScope(String code, UserSession session) {
        return normalize(code) + ":" + session.getId();
    }

    private static String calendar(ReadinessDtos.Snapshot snapshot) {
        StringBuilder result = new StringBuilder(
                "BEGIN:VCALENDAR\r\n"
                        + "VERSION:2.0\r\n"
                        + "PRODID:-//NextStop//Trip Readiness//ZH-CN\r\n"
                        + "CALSCALE:GREGORIAN\r\n");
        for (ReadinessDtos.AnchorDto anchor : snapshot.anchors()) {
            if ("CANCELLED".equals(anchor.status())
                    || anchor.startsAt() == null) continue;
            appendEvent(
                    result,
                    "anchor-" + anchor.id(),
                    anchor.title(),
                    anchor.startsAt(),
                    anchor.endsAt(),
                    anchor.location(),
                    anchor.notes());
        }
        for (ReadinessDtos.TaskDto task : snapshot.tasks()) {
            if (task.dueAt() == null
                    || "DONE".equals(task.status())
                    || "WAIVED".equals(task.status())) continue;
            appendEvent(
                    result,
                    "task-" + task.id(),
                    "待办：" + task.title(),
                    task.dueAt(),
                    task.dueAt().plusMinutes(30),
                    null,
                    task.notes());
        }
        return result.append("END:VCALENDAR\r\n").toString();
    }

    private static void appendEvent(
            StringBuilder calendar,
            String uid,
            String summary,
            OffsetDateTime startsAt,
            OffsetDateTime endsAt,
            String location,
            String description
    ) {
        DateTimeFormatter format = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'");
        calendar.append("BEGIN:VEVENT\r\n")
                .append("UID:").append(escape(uid)).append("@nextstop\r\n")
                .append("DTSTAMP:").append(format.format(
                        OffsetDateTime.now(ZoneOffset.UTC))).append("\r\n")
                .append("DTSTART:").append(format.format(
                        startsAt.withOffsetSameInstant(ZoneOffset.UTC))).append("\r\n");
        if (endsAt != null) {
            calendar.append("DTEND:").append(format.format(
                    endsAt.withOffsetSameInstant(ZoneOffset.UTC))).append("\r\n");
        }
        calendar.append("SUMMARY:").append(escape(summary)).append("\r\n");
        if (location != null) {
            calendar.append("LOCATION:").append(escape(location)).append("\r\n");
        }
        if (description != null) {
            calendar.append("DESCRIPTION:").append(escape(description)).append("\r\n");
        }
        calendar.append("END:VEVENT\r\n");
    }

    private static String escape(String value) {
        return value == null
                ? ""
                : value.replace("\\", "\\\\")
                        .replace("\r", "")
                        .replace("\n", "\\n")
                        .replace(",", "\\,")
                        .replace(";", "\\;");
    }
}
