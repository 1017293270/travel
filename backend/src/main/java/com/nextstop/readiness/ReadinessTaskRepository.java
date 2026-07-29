package com.nextstop.readiness;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

interface ReadinessTaskRepository extends JpaRepository<ReadinessTask, UUID> {
    List<ReadinessTask> findAllByReadinessId(UUID readinessId);
}
