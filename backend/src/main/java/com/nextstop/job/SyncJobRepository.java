package com.nextstop.job;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;

import java.time.Instant;
import java.util.List;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

public interface SyncJobRepository extends JpaRepository<SyncJob, UUID> {
    Page<SyncJob> findAllByOrderByCreatedAtDesc(Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select job from SyncJob job
            where job.status = com.nextstop.job.SyncJobStatus.QUEUED
               or (job.status = com.nextstop.job.SyncJobStatus.RETRY_WAIT
                   and job.nextAttemptAt <= :now)
            order by job.createdAt
            """)
    List<SyncJob> findReady(Instant now, Pageable pageable);

    boolean existsByTypeAndPayloadJsonAndStatusIn(
            String type,
            String payloadJson,
            Collection<SyncJobStatus> statuses
    );

    long countByTypeAndPayloadJsonAndCreatedAtAfter(
            String type,
            String payloadJson,
            Instant createdAfter
    );

    Optional<SyncJob> findFirstByTypeAndPayloadJsonAndStatusInOrderByCreatedAtDesc(
            String type,
            String payloadJson,
            Collection<SyncJobStatus> statuses
    );

    List<SyncJob> findByStatusAndUpdatedAtBefore(
            SyncJobStatus status,
            Instant updatedBefore
    );
}
