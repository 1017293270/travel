package com.nextstop.room;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface TripMemberRepository extends JpaRepository<TripMember, UUID> {
    @EntityGraph(attributePaths = {"preference", "room", "session"})
    Optional<TripMember> findByRoomIdAndSessionId(UUID roomId, UUID sessionId);

    boolean existsBySessionId(UUID sessionId);
}
