package com.nextstop.avatar;

import com.nextstop.room.TripMember;
import com.nextstop.room.TripMemberRepository;
import com.nextstop.room.TripRoom;
import com.nextstop.room.TripRoomRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
class JpaAvatarMemberships implements AvatarMemberships {
    private final TripRoomRepository rooms;
    private final TripMemberRepository members;

    JpaAvatarMemberships(
            TripRoomRepository rooms,
            TripMemberRepository members
    ) {
        this.rooms = rooms;
        this.members = members;
    }

    @Override
    @Transactional(readOnly = true)
    public RoomMembership requireMembership(String roomCode, UUID sessionId) {
        TripRoom room = rooms.findByCodeIgnoreCase(normalize(roomCode))
                .orElseThrow(AvatarException::notFound);
        TripMember actor = room.getMembers().stream()
                .filter(member -> member.getSession().getId().equals(sessionId))
                .findFirst()
                .orElseThrow(AvatarException::notFound);
        Set<UUID> memberIds = room.getMembers().stream()
                .map(TripMember::getId)
                .collect(Collectors.toUnmodifiableSet());
        return new RoomMembership(actor.getId(), memberIds);
    }

    @Override
    @Transactional(readOnly = true)
    public void requireCanRead(UUID targetMemberId, UUID viewerSessionId) {
        TripMember target = members.findById(targetMemberId)
                .orElseThrow(AvatarException::notFound);
        members.findByRoomIdAndSessionId(target.getRoom().getId(), viewerSessionId)
                .orElseThrow(AvatarException::notFound);
    }

    private static String normalize(String roomCode) {
        return roomCode == null ? "" : roomCode.trim().toUpperCase();
    }
}
