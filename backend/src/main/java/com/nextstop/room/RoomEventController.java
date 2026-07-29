package com.nextstop.room;

import com.nextstop.auth.SessionService;
import com.nextstop.auth.UserSession;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/v1/rooms/{code}")
class RoomEventController {
    private final RoomService rooms;
    private final RoomEventHub events;
    private final SessionService sessions;

    RoomEventController(
            RoomService rooms,
            RoomEventHub events,
            SessionService sessions
    ) {
        this.rooms = rooms;
        this.events = events;
        this.sessions = sessions;
    }

    @GetMapping(path = "/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    SseEmitter events(
            @PathVariable String code,
            HttpServletRequest request
    ) {
        UserSession session = sessions.current(request);
        TripRoom room = rooms.requireRoom(code);
        rooms.requireMember(room, session);
        return events.connect(room.getCode());
    }
}
