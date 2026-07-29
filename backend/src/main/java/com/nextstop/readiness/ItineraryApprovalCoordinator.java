package com.nextstop.readiness;

import com.nextstop.auth.UserSession;
import com.nextstop.itinerary.ItineraryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static com.nextstop.readiness.TripReadiness.*;

@Service
public class ItineraryApprovalCoordinator {
    private final TripReadiness readiness;
    private final ItineraryService itineraries;

    public ItineraryApprovalCoordinator(
            TripReadiness readiness,
            ItineraryService itineraries
    ) {
        this.readiness = readiness;
        this.itineraries = itineraries;
    }

    @Transactional
    public MemberReply approve(
            String roomCode,
            UserSession actor,
            UUID draftId,
            ReadinessDtos.ApprovalRequest input
    ) {
        MemberReply reply = readiness.exchange(new Act(
                new RoomCode(roomCode),
                new AuthenticatedActor(actor.getId()),
                input.expectedRevision(),
                input.commandId(),
                new SetConfirmation(
                        new ItineraryDecision(
                                draftId,
                                input.draftVersion(),
                                input.planningFactsHash()),
                        input.approved())));
        if (reply.transition() == Transition.ITINERARY_APPROVED) {
            // This joins the same transaction as the second approval. The
            // readiness decision and version switch therefore commit together.
            itineraries.activate(roomCode, draftId, actor);
        }
        return reply;
    }
}
