package com.nextstop.readiness;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

interface ReadinessStateRepository extends JpaRepository<ReadinessState, UUID> {
    Optional<ReadinessState> findByRoomId(UUID roomId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select readiness from ReadinessState readiness where readiness.roomId = :roomId")
    Optional<ReadinessState> findLockedByRoomId(UUID roomId);
}
