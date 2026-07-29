package com.nextstop.readiness;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

interface ReadinessAuditRepository
        extends JpaRepository<ReadinessAudit, UUID> {
}
