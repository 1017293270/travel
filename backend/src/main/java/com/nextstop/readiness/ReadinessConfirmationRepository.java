package com.nextstop.readiness;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface ReadinessConfirmationRepository extends JpaRepository<ReadinessConfirmation, UUID> {
    List<ReadinessConfirmation> findAllByReadinessId(UUID readinessId);

    Optional<ReadinessConfirmation> findByReadinessIdAndMemberIdAndTargetKind(
            UUID readinessId, UUID memberId, String targetKind);

    void deleteByReadinessIdAndMemberIdAndTargetKind(
            UUID readinessId, UUID memberId, String targetKind);

    void deleteByReadinessIdAndTargetKind(UUID readinessId, String targetKind);
}
