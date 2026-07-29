package com.nextstop.readiness;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;
import java.util.UUID;

interface ReadinessProfileRepository extends JpaRepository<ReadinessProfile, UUID> {
    Optional<ReadinessProfile> findByReadinessIdAndMemberId(
            UUID readinessId, UUID memberId);

    List<ReadinessProfile> findAllByReadinessId(UUID readinessId);
}
