package com.nextstop.itinerary;

import com.nextstop.auth.UserSession;
import com.nextstop.common.ApiException;
import com.nextstop.room.TripMember;
import com.nextstop.room.TripRoom;
import com.nextstop.room.TripRoomRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class ItineraryService {
    private final TripRoomRepository rooms;
    private final ItineraryRepository itineraries;

    public ItineraryService(TripRoomRepository rooms, ItineraryRepository itineraries) {
        this.rooms = rooms;
        this.itineraries = itineraries;
    }

    @Transactional(readOnly = true)
    public List<ItineraryDtos.ItineraryDto> list(String code, UserSession session) {
        TripRoom room = room(code);
        requireMember(room, session);
        return itineraries.findByRoomIdOrderByCreatedAtDesc(room.getId()).stream()
                .map(ItineraryDtos.ItineraryDto::from)
                .toList();
    }

    @Transactional
    public ItineraryDtos.ItineraryDto activate(
            String code,
            UUID draftId,
            UserSession session
    ) {
        TripRoom room = lockedRoom(code);
        requireMember(room, session);
        ItineraryVersion draft = itinerary(draftId);
        ensureInRoom(draft, room);
        if (draft.getStatus() != ItineraryStatus.AI_DRAFT) {
            throw new ApiException(HttpStatus.CONFLICT, "只有 AI 草稿可以被采用");
        }
        itineraries.findByRoomIdAndStatus(room.getId(), ItineraryStatus.ACTIVE)
                .forEach(ItineraryVersion::archive);
        itineraries.findByRoomIdAndStatus(room.getId(), ItineraryStatus.AI_DRAFT)
                .stream()
                .filter(value -> !value.getId().equals(draft.getId()))
                .forEach(ItineraryVersion::archive);
        itineraries.flush();
        draft.activate();
        return ItineraryDtos.ItineraryDto.from(itineraries.save(draft));
    }

    @Transactional
    public ItineraryDtos.ItineraryDto update(
            String code,
            UUID versionId,
            ItineraryDtos.UpdateRequest input,
            UserSession session
    ) {
        TripRoom room = lockedRoom(code);
        requireMember(room, session);
        ItineraryVersion itinerary = itinerary(versionId);
        ensureInRoom(itinerary, room);
        if (itinerary.getStatus() == ItineraryStatus.ARCHIVED) {
            throw new ApiException(HttpStatus.CONFLICT, "已归档的行程不能直接修改");
        }
        if (input.summary() != null) {
            itinerary.updateSummary(input.summary().trim());
        }
        return ItineraryDtos.ItineraryDto.from(itineraries.save(itinerary));
    }

    private TripRoom room(String code) {
        return rooms.findByCodeIgnoreCase(normalize(code))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "没有找到这个旅行房间"));
    }

    private TripRoom lockedRoom(String code) {
        return rooms.findLockedByCode(normalize(code))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "没有找到这个旅行房间"));
    }

    private ItineraryVersion itinerary(UUID id) {
        return itineraries.findDetailedById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "没有找到这版行程"));
    }

    static TripMember requireMember(TripRoom room, UserSession session) {
        return room.getMembers().stream()
                .filter(value -> value.getSession().getId().equals(session.getId()))
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "请先加入这个旅行房间"));
    }

    private static void ensureInRoom(ItineraryVersion itinerary, TripRoom room) {
        if (!itinerary.getRoom().getId().equals(room.getId())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "没有找到这版行程");
        }
    }

    private static String normalize(String code) {
        return code == null ? "" : code.trim().toUpperCase();
    }
}
