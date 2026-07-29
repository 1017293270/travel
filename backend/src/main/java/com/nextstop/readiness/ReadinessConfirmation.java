package com.nextstop.readiness;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "readiness_confirmation", uniqueConstraints = @UniqueConstraint(
        name = "uk_readiness_confirmation_member_kind",
        columnNames = {"readiness_id", "member_id", "target_kind"}))
class ReadinessConfirmation {
    @Id
    @GeneratedValue
    private UUID id;

    @Column(name = "readiness_id", nullable = false)
    private UUID readinessId;

    @Column(name = "member_id", nullable = false)
    private UUID memberId;

    @Column(name = "target_kind", nullable = false, length = 24)
    private String targetKind;

    @Column(name = "target_id", nullable = false, length = 80)
    private String targetId;

    @Column(name = "target_revision", nullable = false)
    private long targetRevision;

    @Column(name = "target_fingerprint", nullable = false, length = 128)
    private String targetFingerprint;

    @Column(name = "confirmed_at", nullable = false)
    private Instant confirmedAt;

    protected ReadinessConfirmation() {}

    ReadinessConfirmation(
            UUID readinessId,
            UUID memberId,
            String targetKind,
            String targetId,
            long targetRevision,
            String targetFingerprint
    ) {
        this.readinessId = readinessId;
        this.memberId = memberId;
        this.targetKind = targetKind;
        updateTarget(targetId, targetRevision, targetFingerprint);
    }

    UUID getMemberId() { return memberId; }
    String getTargetKind() { return targetKind; }
    String getTargetId() { return targetId; }
    long getTargetRevision() { return targetRevision; }
    String getTargetFingerprint() { return targetFingerprint; }

    void updateTarget(String targetId, long targetRevision, String targetFingerprint) {
        this.targetId = targetId;
        this.targetRevision = targetRevision;
        this.targetFingerprint = targetFingerprint;
        this.confirmedAt = Instant.now();
    }
}
