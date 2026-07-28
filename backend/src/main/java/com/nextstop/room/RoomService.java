package com.nextstop.room;

import com.nextstop.auth.UserSession;
import com.nextstop.common.ApiException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.List;

@Service
public class RoomService {
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final String[] MEMBER_COLORS = {"#2E4A45", "#C2402A"};
    private static final SecureRandom RANDOM = new SecureRandom();

    private final TripRoomRepository rooms;

    public RoomService(TripRoomRepository rooms) {
        this.rooms = rooms;
    }

    @Transactional(readOnly = true)
    public RoomDtos.RoomDto get(String code, UserSession session) {
        return dto(requireRoom(code), session);
    }

    @Transactional
    public RoomDtos.RoomDto create(RoomDtos.CreateRoomRequest input, UserSession session) {
        if (input.endDate().isBefore(input.startDate())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "结束日期不能早于开始日期");
        }
        for (int attempt = 0; attempt < 8; attempt++) {
            TripRoom room = new TripRoom(
                    roomCode(), input.name().trim(), input.startDate(), input.endDate(),
                    input.budget(), session.getId());
            room.addMember(new TripMember(
                    room, session, input.displayName().trim(), input.departureCity().trim(),
                    MEMBER_COLORS[0], MemberRole.OWNER));
            try {
                return dto(rooms.saveAndFlush(room), session);
            } catch (DataIntegrityViolationException collision) {
                if (attempt == 7) throw collision;
            }
        }
        throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "房间码生成失败，请重试");
    }

    @Transactional
    public RoomDtos.RoomDto join(
            String code,
            RoomDtos.JoinRoomRequest input,
            UserSession session
    ) {
        TripRoom room = rooms.findLockedByCode(normalizeCode(code))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "没有找到这个旅行房间"));
        TripMember existing = currentMember(room, session);
        if (existing != null) return dto(room, session);
        if (room.getMembers().size() >= 2) {
            throw new ApiException(HttpStatus.CONFLICT, "这个旅行房间已经有两个人了");
        }
        room.addMember(new TripMember(
                room, session, input.displayName().trim(), input.departureCity().trim(),
                MEMBER_COLORS[1], MemberRole.GUEST));
        return dto(rooms.save(room), session);
    }

    @Transactional
    public RoomDtos.RoomDto savePreferences(
            String code,
            RoomDtos.PreferenceRequest input,
            UserSession session
    ) {
        TripRoom room = rooms.findLockedByCode(normalizeCode(code))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "没有找到这个旅行房间"));
        TripMember member = currentMember(room, session);
        if (member == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "请先加入这个旅行房间");
        }
        List<String> interests = input.interests().stream()
                .map(String::trim).distinct().toList();
        if (interests.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "请至少选择一个兴趣");
        }
        member.savePreference(input.pace(), interests);
        room.refreshStatus();
        return dto(rooms.save(room), session);
    }

    @Transactional(readOnly = true)
    public TripRoom requireRoom(String code) {
        return rooms.findByCodeIgnoreCase(normalizeCode(code))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "没有找到这个旅行房间"));
    }

    public TripMember requireMember(TripRoom room, UserSession session) {
        TripMember member = currentMember(room, session);
        if (member == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "请先加入这个旅行房间");
        }
        return member;
    }

    private RoomDtos.RoomDto dto(TripRoom room, UserSession session) {
        TripMember current = currentMember(room, session);
        return new RoomDtos.RoomDto(
                room.getCode(),
                room.getName(),
                room.getStartDate(),
                room.getEndDate(),
                room.getBudget(),
                room.getStatus().name().toLowerCase(),
                current == null ? null : current.getId(),
                room.getVoteRound(),
                room.getMembers().stream()
                        .map(member -> RoomDtos.MemberDto.from(member, current != null))
                        .toList()
        );
    }

    private static TripMember currentMember(TripRoom room, UserSession session) {
        if (session == null) return null;
        return room.getMembers().stream()
                .filter(member -> member.getSession().getId().equals(session.getId()))
                .findFirst().orElse(null);
    }

    private static String normalizeCode(String code) {
        return code == null ? "" : code.trim().toUpperCase();
    }

    private static String roomCode() {
        StringBuilder result = new StringBuilder(6);
        for (int i = 0; i < 6; i++) {
            result.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return result.toString();
    }
}
