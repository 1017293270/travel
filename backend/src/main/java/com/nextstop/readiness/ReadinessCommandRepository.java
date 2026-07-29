package com.nextstop.readiness;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

interface ReadinessCommandRepository extends JpaRepository<ReadinessCommand, UUID> {
    Optional<ReadinessCommand> findByReadinessIdAndCommandId(
            UUID readinessId, UUID commandId);
}
