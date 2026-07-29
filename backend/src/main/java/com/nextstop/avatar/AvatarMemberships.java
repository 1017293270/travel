package com.nextstop.avatar;

import java.util.Set;
import java.util.UUID;

interface AvatarMemberships {
    RoomMembership requireMembership(String roomCode, UUID sessionId);

    void requireCanRead(UUID targetMemberId, UUID viewerSessionId);
}

record RoomMembership(UUID actorMemberId, Set<UUID> memberIds) {
    RoomMembership {
        memberIds = Set.copyOf(memberIds);
    }

    boolean contains(UUID memberId) {
        return memberIds.contains(memberId);
    }
}
