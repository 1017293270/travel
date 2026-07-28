package com.nextstop.ai;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AiRunRepository extends JpaRepository<AiRun, UUID> {
    @EntityGraph(attributePaths = {"room", "member"})
    @Query("select run from AiRun run where run.id = :id")
    Optional<AiRun> findWithRoomAndMemberById(UUID id);

    long countByRoomIdAndStatusIn(UUID roomId, Collection<AiRunStatus> statuses);

    long countByRoomIdAndCreatedAtAfter(UUID roomId, Instant createdAfter);

    @EntityGraph(attributePaths = {"room", "member"})
    Page<AiRun> findAllByOrderByCreatedAtDesc(Pageable pageable);

    List<AiRun> findByStatusIn(Collection<AiRunStatus> statuses);

    List<AiRun> findByStatusInAndUpdatedAtBefore(
            Collection<AiRunStatus> statuses,
            Instant updatedBefore
    );
}
