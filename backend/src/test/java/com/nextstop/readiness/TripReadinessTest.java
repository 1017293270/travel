package com.nextstop.readiness;

import com.nextstop.auth.UserSession;
import com.nextstop.auth.UserSessionRepository;
import com.nextstop.catalog.City;
import com.nextstop.catalog.CityRepository;
import com.nextstop.catalog.Province;
import com.nextstop.catalog.ProvinceRepository;
import com.nextstop.room.MemberRole;
import com.nextstop.room.TripMember;
import com.nextstop.room.TripRoom;
import com.nextstop.room.TripRoomRepository;
import com.nextstop.itinerary.ItineraryRepository;
import com.nextstop.itinerary.ItineraryReadinessStatus;
import com.nextstop.itinerary.ItineraryStatus;
import com.nextstop.itinerary.ItineraryVersion;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.nextstop.readiness.TripReadiness.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class TripReadinessTest {
    @Autowired TripReadiness readiness;
    @Autowired UserSessionRepository sessions;
    @Autowired TripRoomRepository rooms;
    @Autowired ProvinceRepository provinces;
    @Autowired CityRepository cities;
    @Autowired ItineraryRepository itineraries;

    private UserSession firstSession;
    private UserSession secondSession;
    private TripRoom room;
    private City firstCity;

    @BeforeEach
    void setUp() {
        firstSession = sessions.save(new UserSession("readiness-first-session"));
        secondSession = sessions.save(new UserSession("readiness-second-session"));
        room = new TripRoom(
                "RDY001",
                "夏日旅行",
                LocalDate.now().plusDays(20),
                LocalDate.now().plusDays(24),
                5_000,
                firstSession.getId());
        room.addMember(new TripMember(
                room, firstSession, "阿青", "成都", "#C2402A", MemberRole.OWNER));
        room.addMember(new TripMember(
                room, secondSession, "小屿", "杭州", "#2E4A45", MemberRole.GUEST));
        room = rooms.saveAndFlush(room);

        Province province = provinces.save(new Province("990000", "测试省", "测试", 99));
        firstCity = cities.save(new City(
                province,
                "990100",
                "青城",
                new BigDecimal("104.0665410"),
                new BigDecimal("30.5722690")));
    }

    @Test
    void sameDestinationNeedsTwoDifferentMembersBeforeItBecomesFinal() {
        MemberReply initial = readiness.exchange(
                new Inspect(new RoomCode(room.getCode()), actor(firstSession)));
        DestinationDecision target =
                new DestinationDecision(firstCity.getId(), 1, "match-fingerprint-1");

        MemberReply firstVote = readiness.exchange(new Act(
                new RoomCode(room.getCode()),
                actor(firstSession),
                initial.view().revision(),
                UUID.randomUUID(),
                new SetConfirmation(target, true)));

        assertThat(firstVote.transition()).isEqualTo(Transition.WAITING_FOR_PARTNER);
        assertThat(firstVote.view().finalDestinationCityId()).isNull();

        MemberReply secondVote = readiness.exchange(new Act(
                new RoomCode(room.getCode()),
                actor(secondSession),
                firstVote.view().revision(),
                UUID.randomUUID(),
                new SetConfirmation(target, true)));

        assertThat(secondVote.transition()).isEqualTo(Transition.DESTINATION_FINALIZED);
        assertThat(secondVote.view().finalDestinationCityId()).isEqualTo(firstCity.getId());
    }

    @Test
    void planningFactsChangeForConstraintsAndAnchorsButNotForTasks() {
        MemberReply initial = readiness.exchange(
                new Inspect(new RoomCode(room.getCode()), actor(firstSession)));
        AnchorInput tentative = new AnchorInput(
                UUID.randomUUID(),
                AnchorKind.RESERVATION,
                "尚未确认的候选预约",
                null,
                null,
                "候选场馆",
                null,
                null,
                Map.of());
        MemberReply planned = readiness.exchange(new Act(
                new RoomCode(room.getCode()),
                actor(firstSession),
                initial.view().revision(),
                UUID.randomUUID(),
                new EditReadiness(new EditBatch(
                        List.of(tentative), Set.of(), List.of(), Set.of(), Set.of()))));

        assertThat(planned.view().anchors().get(0).status())
                .isEqualTo(AnchorStatus.PLANNED);
        assertThat(planned.view().planningInputVersion())
                .isEqualTo(initial.view().planningInputVersion());
        assertThat(planned.view().factsHash()).isEqualTo(initial.view().factsHash());

        MemberReply profiled = readiness.exchange(new Act(
                new RoomCode(room.getCode()),
                actor(firstSession),
                planned.view().revision(),
                UUID.randomUUID(),
                new UpdateProfile(Map.of("pace", "RELAXED"))));

        assertThat(profiled.view().planningInputVersion()).isEqualTo(1);
        assertThat(profiled.view().factsHash()).isNotEqualTo(initial.view().factsHash());

        AnchorInput flight = new AnchorInput(
                UUID.randomUUID(),
                AnchorKind.TRANSPORT,
                AnchorStatus.CONFIRMED,
                "CA1234",
                OffsetDateTime.parse("2026-08-18T09:00:00+08:00"),
                OffsetDateTime.parse("2026-08-18T12:00:00+08:00"),
                "天府机场",
                "BOOKING-1",
                OffsetDateTime.parse("2026-08-17T20:00:00+08:00"),
                "靠窗",
                Map.of("carrier", "Air China"));
        MemberReply anchored = readiness.exchange(new Act(
                new RoomCode(room.getCode()),
                actor(secondSession),
                profiled.view().revision(),
                UUID.randomUUID(),
                new EditReadiness(new EditBatch(
                        List.of(flight), Set.of(), List.of(), Set.of(), Set.of()))));

        assertThat(anchored.view().planningInputVersion()).isEqualTo(2);
        assertThat(anchored.view().factsHash()).isNotEqualTo(profiled.view().factsHash());
        AnchorView savedFlight = anchored.view().anchors().stream()
                .filter(anchor -> anchor.id().equals(flight.id()))
                .findFirst()
                .orElseThrow();
        assertThat(savedFlight.remindAt())
                .isEqualTo(OffsetDateTime.parse("2026-08-17T20:00:00+08:00"));
        assertThat(savedFlight.updatedByMemberId()).isNotNull();

        TaskInput task = new TaskInput(
                UUID.randomUUID(),
                "准备充电宝",
                null,
                null,
                OffsetDateTime.parse("2026-08-16T20:00:00+08:00"),
                flight.id(),
                TaskStatus.OPEN,
                10);
        MemberReply tasked = readiness.exchange(new Act(
                new RoomCode(room.getCode()),
                actor(firstSession),
                anchored.view().revision(),
                UUID.randomUUID(),
                new EditReadiness(new EditBatch(
                        List.of(), Set.of(), List.of(task), Set.of(), Set.of()))));

        assertThat(tasked.view().planningInputVersion())
                .isEqualTo(anchored.view().planningInputVersion());
        assertThat(tasked.view().factsHash()).isEqualTo(anchored.view().factsHash());
        assertThat(tasked.view().tasks().get(0).anchorId()).isEqualTo(flight.id());
    }

    @Test
    void repeatingTheSameCommandIdIsAnIdempotentReplay() {
        MemberReply initial = readiness.exchange(
                new Inspect(new RoomCode(room.getCode()), actor(firstSession)));
        UUID commandId = UUID.randomUUID();
        Act command = new Act(
                new RoomCode(room.getCode()),
                actor(firstSession),
                initial.view().revision(),
                commandId,
                new UpdateProfile(Map.of("budgetRule", "split-evenly")));

        MemberReply first = readiness.exchange(command);
        MemberReply replay = readiness.exchange(command);

        assertThat(replay.transition()).isEqualTo(Transition.IDEMPOTENT_REPLAY);
        assertThat(replay.view().revision()).isEqualTo(first.view().revision());
        assertThat(replay.view().profiles()).isEqualTo(first.view().profiles());
    }

    @Test
    void nonMemberCannotInspectAnotherRoomsReadiness() {
        UserSession outsider = sessions.save(
                new UserSession("readiness-outsider-session"));

        assertThatThrownBy(() -> readiness.exchange(
                new Inspect(new RoomCode(room.getCode()), actor(outsider))))
                .isInstanceOfSatisfying(ReadinessFault.class, fault -> {
                    assertThat(fault.code())
                            .isEqualTo(ReadinessFault.Code.NOT_MEMBER);
                    assertThat(fault.status()).isEqualTo(404);
                });
    }

    @Test
    void reviewedOrderPrefillCreatesAnAttributedAnchor() {
        MemberReply initial = readiness.exchange(
                new Inspect(new RoomCode(room.getCode()), actor(firstSession)));
        AnchorInput reviewed = new AnchorInput(
                null,
                AnchorKind.LODGING,
                AnchorStatus.PLANNED,
                "Reviewed hotel",
                OffsetDateTime.parse("2026-08-18T15:00:00+08:00"),
                OffsetDateTime.parse("2026-08-20T11:00:00+08:00"),
                "Chengdu",
                "ORDER-1",
                null,
                "Reviewed by the traveler",
                Map.of());

        MemberReply accepted = readiness.exchange(new Act(
                new RoomCode(room.getCode()),
                actor(firstSession),
                initial.view().revision(),
                UUID.randomUUID(),
                new AcceptOrderPrefill(
                        UUID.randomUUID(), "issued-proof", List.of(reviewed))));

        assertThat(accepted.transition()).isEqualTo(Transition.PREFILL_ACCEPTED);
        assertThat(accepted.view().anchors()).singleElement()
                .extracting(AnchorView::source)
                .isEqualTo(AnchorSource.PREFILL);
    }

    @Test
    void staleRevisionIsReportedAsA409DomainFault() {
        MemberReply initial = readiness.exchange(
                new Inspect(new RoomCode(room.getCode()), actor(firstSession)));
        readiness.exchange(new Act(
                new RoomCode(room.getCode()),
                actor(firstSession),
                initial.view().revision(),
                UUID.randomUUID(),
                new UpdateProfile(Map.of("pace", "RELAXED"))));

        assertThatThrownBy(() -> readiness.exchange(new Act(
                new RoomCode(room.getCode()),
                actor(secondSession),
                initial.view().revision(),
                UUID.randomUUID(),
                new UpdateProfile(Map.of("pace", "FAST")))))
                .isInstanceOfSatisfying(ReadinessFault.class, fault -> {
                    assertThat(fault.code()).isEqualTo(ReadinessFault.Code.STALE_REVISION);
                    assertThat(fault.status()).isEqualTo(409);
                    assertThat(fault.currentRevision()).isEqualTo(initial.view().revision() + 1);
                });
    }

    @Test
    void planningProjectionContainsBothProfilesAndConfirmedAnchorsOnly() {
        MemberReply current = readiness.exchange(
                new Inspect(new RoomCode(room.getCode()), actor(firstSession)));
        current = readiness.exchange(new Act(
                new RoomCode(room.getCode()),
                actor(firstSession),
                current.view().revision(),
                UUID.randomUUID(),
                new UpdateProfile(Map.of("pace", "RELAXED"))));
        current = readiness.exchange(new Act(
                new RoomCode(room.getCode()),
                actor(secondSession),
                current.view().revision(),
                UUID.randomUUID(),
                new UpdateProfile(Map.of("diet", "VEGETARIAN"))));

        AnchorInput hotel = new AnchorInput(
                UUID.randomUUID(),
                AnchorKind.LODGING,
                AnchorStatus.CONFIRMED,
                "青城山民宿",
                OffsetDateTime.parse("2026-08-18T15:00:00+08:00"),
                OffsetDateTime.parse("2026-08-20T11:00:00+08:00"),
                "青城山镇",
                "HOTEL-1",
                "房型和证件号属于两人私密信息",
                Map.of(
                        "venue", "front desk",
                        "orderNumber", "PRIVATE-ORDER-9"));
        TaskInput privateTask = new TaskInput(
                UUID.randomUUID(),
                "带身份证",
                "协作任务不应进入 AI planning facts",
                null,
                null,
                false,
                1);
        AnchorInput cancelledReservation = new AnchorInput(
                UUID.randomUUID(),
                AnchorKind.RESERVATION,
                AnchorStatus.CONFIRMED,
                "已取消的预约",
                OffsetDateTime.parse("2026-08-19T10:00:00+08:00"),
                OffsetDateTime.parse("2026-08-19T11:00:00+08:00"),
                "旧场馆",
                null,
                null,
                Map.of());
        current = readiness.exchange(new Act(
                new RoomCode(room.getCode()),
                actor(firstSession),
                current.view().revision(),
                UUID.randomUUID(),
                new EditReadiness(new EditBatch(
                        List.of(hotel, cancelledReservation),
                        Set.of(),
                        List.of(privateTask),
                        Set.of(),
                        Set.of()))));
        current = readiness.exchange(new Act(
                new RoomCode(room.getCode()),
                actor(secondSession),
                current.view().revision(),
                UUID.randomUUID(),
                new EditReadiness(new EditBatch(
                        List.of(),
                        Set.of(cancelledReservation.id()),
                        List.of(),
                        Set.of(),
                        Set.of()))));

        DestinationDecision destination =
                new DestinationDecision(firstCity.getId(), 1, "final-match");
        current = readiness.exchange(new Act(
                new RoomCode(room.getCode()),
                actor(firstSession),
                current.view().revision(),
                UUID.randomUUID(),
                new SetConfirmation(destination, true)));
        current = readiness.exchange(new Act(
                new RoomCode(room.getCode()),
                actor(secondSession),
                current.view().revision(),
                UUID.randomUUID(),
                new SetConfirmation(destination, true)));

        ConfirmedPlanningFacts facts = readiness.confirmedForPlanning(
                new PlanningRequest(room.getId(), firstCity.getId()));

        assertThat(facts.factsHash()).isEqualTo(current.view().factsHash());
        assertThat(facts.memberConstraints())
                .containsEntry(memberId(firstSession), Map.of("pace", "RELAXED"))
                .containsEntry(memberId(secondSession), Map.of("diet", "VEGETARIAN"));
        assertThat(facts.anchors())
                .extracting(ConfirmedAnchor::id)
                .containsExactly(hotel.id());
        assertThat(facts.anchors().get(0).details())
                .containsExactlyEntriesOf(Map.of("venue", "front desk"));
    }

    @Test
    void itineraryApprovalNeedsBothMembersAndOnlyReturnsAnActivationTransition() {
        MemberReply current = readiness.exchange(
                new Inspect(new RoomCode(room.getCode()), actor(firstSession)));
        DestinationDecision destination =
                new DestinationDecision(firstCity.getId(), 1, "approved-city");
        current = readiness.exchange(new Act(
                new RoomCode(room.getCode()),
                actor(firstSession),
                current.view().revision(),
                UUID.randomUUID(),
                new SetConfirmation(destination, true)));
        current = readiness.exchange(new Act(
                new RoomCode(room.getCode()),
                actor(secondSession),
                current.view().revision(),
                UUID.randomUUID(),
                new SetConfirmation(destination, true)));
        ItineraryVersion draft = new ItineraryVersion(
                room,
                firstCity,
                "两日慢游",
                List.of(),
                List.of(),
                "AI");
        draft.capturePlanningFacts(
                current.view().planningInputVersion(),
                current.view().factsHash());
        draft = itineraries.saveAndFlush(draft);
        ItineraryVersion finalDraft = draft;
        ItineraryDecision approval = new ItineraryDecision(
                draft.getId(), 0, current.view().factsHash());

        MemberReply finalCurrent = current;
        ItineraryVersion staleDraft = new ItineraryVersion(
                room,
                firstCity,
                "旧输入行程",
                List.of(),
                List.of(),
                "AI");
        staleDraft.capturePlanningFacts(
                current.view().planningInputVersion() - 1,
                "outdated-facts");
        staleDraft = itineraries.saveAndFlush(staleDraft);
        ItineraryVersion finalStaleDraft = staleDraft;
        assertThatThrownBy(() -> readiness.exchange(new Act(
                new RoomCode(room.getCode()),
                actor(firstSession),
                finalCurrent.view().revision(),
                UUID.randomUUID(),
                new SetConfirmation(
                        new ItineraryDecision(
                                finalStaleDraft.getId(),
                                finalStaleDraft.getVersion(),
                                finalCurrent.view().factsHash()),
                        true))))
                .isInstanceOfSatisfying(ReadinessFault.class, fault ->
                        assertThat(fault.code())
                                .isEqualTo(ReadinessFault.Code.STALE_PLANNING_INPUT));

        assertThatThrownBy(() -> readiness.exchange(new Act(
                new RoomCode(room.getCode()),
                actor(firstSession),
                finalCurrent.view().revision(),
                UUID.randomUUID(),
                new SetConfirmation(
                        new ItineraryDecision(
                                finalDraft.getId(),
                                99,
                                finalCurrent.view().factsHash()),
                        true))))
                .isInstanceOfSatisfying(ReadinessFault.class, fault -> {
                    assertThat(fault.code())
                            .isEqualTo(ReadinessFault.Code.STALE_ITINERARY_DRAFT);
                    assertThat(fault.status()).isEqualTo(409);
                });

        MemberReply firstApproval = readiness.exchange(new Act(
                new RoomCode(room.getCode()),
                actor(firstSession),
                current.view().revision(),
                UUID.randomUUID(),
                new SetConfirmation(approval, true)));
        assertThat(firstApproval.transition()).isEqualTo(Transition.WAITING_FOR_PARTNER);
        assertThat(firstApproval.view().approvedItineraryId()).isNull();

        MemberReply secondApproval = readiness.exchange(new Act(
                new RoomCode(room.getCode()),
                actor(secondSession),
                firstApproval.view().revision(),
                UUID.randomUUID(),
                new SetConfirmation(approval, true)));

        assertThat(secondApproval.transition()).isEqualTo(Transition.ITINERARY_APPROVED);
        assertThat(secondApproval.view().approvedItineraryId()).isEqualTo(draft.getId());
        assertThat(itineraries.findById(draft.getId()).orElseThrow().getStatus())
                .isEqualTo(ItineraryStatus.AI_DRAFT);
    }

    @Test
    void aDifferentChoiceDoesNotEraseTheLastFinalDestination() {
        City otherCity = cities.save(new City(
                firstCity.getProvince(),
                "990200",
                "海城",
                new BigDecimal("121.4737010"),
                new BigDecimal("31.2304160")));
        MemberReply current = readiness.exchange(
                new Inspect(new RoomCode(room.getCode()), actor(firstSession)));
        DestinationDecision firstDecision =
                new DestinationDecision(firstCity.getId(), 1, "first-final");
        current = readiness.exchange(new Act(
                new RoomCode(room.getCode()),
                actor(firstSession),
                current.view().revision(),
                UUID.randomUUID(),
                new SetConfirmation(firstDecision, true)));
        current = readiness.exchange(new Act(
                new RoomCode(room.getCode()),
                actor(secondSession),
                current.view().revision(),
                UUID.randomUUID(),
                new SetConfirmation(firstDecision, true)));

        MemberReply disagreement = readiness.exchange(new Act(
                new RoomCode(room.getCode()),
                actor(firstSession),
                current.view().revision(),
                UUID.randomUUID(),
                new SetConfirmation(
                        new DestinationDecision(otherCity.getId(), 1, "second-candidate"),
                        true)));

        assertThat(disagreement.transition()).isEqualTo(Transition.WAITING_FOR_ALIGNMENT);
        assertThat(disagreement.view().finalDestinationCityId())
                .isEqualTo(firstCity.getId());
    }

    @Test
    void changingPlanningFactsMarksTheActiveItineraryStale() {
        MemberReply current = readiness.exchange(
                new Inspect(new RoomCode(room.getCode()), actor(firstSession)));
        DestinationDecision destination =
                new DestinationDecision(firstCity.getId(), 1, "active-city");
        current = readiness.exchange(new Act(
                new RoomCode(room.getCode()),
                actor(firstSession),
                current.view().revision(),
                UUID.randomUUID(),
                new SetConfirmation(destination, true)));
        current = readiness.exchange(new Act(
                new RoomCode(room.getCode()),
                actor(secondSession),
                current.view().revision(),
                UUID.randomUUID(),
                new SetConfirmation(destination, true)));

        ItineraryVersion active = new ItineraryVersion(
                room,
                firstCity,
                "当前行程",
                List.of(),
                List.of(),
                "AI");
        active.capturePlanningFacts(
                current.view().planningInputVersion(),
                current.view().factsHash());
        active.activate();
        active = itineraries.saveAndFlush(active);

        readiness.exchange(new Act(
                new RoomCode(room.getCode()),
                actor(firstSession),
                current.view().revision(),
                UUID.randomUUID(),
                new UpdateProfile(Map.of("pace", "FAST"))));

        assertThat(itineraries.findById(active.getId()).orElseThrow()
                .getReadinessStatus()).isEqualTo(ItineraryReadinessStatus.STALE);
    }

    private static AuthenticatedActor actor(UserSession session) {
        return new AuthenticatedActor(session.getId());
    }

    private UUID memberId(UserSession session) {
        return room.getMembers().stream()
                .filter(member -> member.getSession().getId().equals(session.getId()))
                .findFirst()
                .orElseThrow()
                .getId();
    }
}
