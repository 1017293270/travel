package com.nextstop.room;

import com.nextstop.auth.SessionService;
import com.nextstop.auth.UserSession;
import com.nextstop.common.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/rooms")
public class RoomController {
    private final RoomService rooms;
    private final SessionService sessions;

    public RoomController(RoomService rooms, SessionService sessions) {
        this.rooms = rooms;
        this.sessions = sessions;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<RoomDtos.RoomDto> create(
            @Valid @RequestBody RoomDtos.CreateRoomRequest input,
            HttpServletRequest request
    ) {
        return ApiResponse.of(rooms.create(input, current(request)));
    }

    @GetMapping("/{code}")
    ApiResponse<RoomDtos.RoomDto> get(@PathVariable String code, HttpServletRequest request) {
        return ApiResponse.of(rooms.get(code, sessions.currentOrNull(request)));
    }

    @PostMapping("/{code}/join")
    ApiResponse<RoomDtos.RoomDto> join(
            @PathVariable String code,
            @Valid @RequestBody RoomDtos.JoinRoomRequest input,
            HttpServletRequest request
    ) {
        return ApiResponse.of(rooms.join(code, input, current(request)));
    }

    @PutMapping("/{code}/preferences")
    ApiResponse<RoomDtos.RoomDto> preferences(
            @PathVariable String code,
            @Valid @RequestBody RoomDtos.PreferenceRequest input,
            HttpServletRequest request
    ) {
        return ApiResponse.of(rooms.savePreferences(code, input, current(request)));
    }

    @PatchMapping("/{code}/members/me")
    ApiResponse<RoomDtos.RoomDto> updateMe(
            @PathVariable String code,
            @Valid @RequestBody RoomDtos.UpdateMemberRequest input,
            HttpServletRequest request
    ) {
        return ApiResponse.of(rooms.updateCurrentMember(code, input, current(request)));
    }

    private UserSession current(HttpServletRequest request) {
        return sessions.current(request);
    }
}
