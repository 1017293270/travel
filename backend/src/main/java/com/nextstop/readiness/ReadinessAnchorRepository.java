package com.nextstop.readiness;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

interface ReadinessAnchorRepository extends JpaRepository<ReadinessAnchor, UUID> {
    List<ReadinessAnchor> findAllByReadinessId(UUID readinessId);
}
