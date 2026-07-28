package com.nextstop.room;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface TripRoomRepository extends JpaRepository<TripRoom, UUID> {
    @EntityGraph(attributePaths = {"members", "members.session", "members.preference"})
    Optional<TripRoom> findByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCase(String code);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @EntityGraph(attributePaths = {"members", "members.session", "members.preference"})
    @Query("select r from TripRoom r where upper(r.code) = upper(:code)")
    Optional<TripRoom> findLockedByCode(String code);
}
