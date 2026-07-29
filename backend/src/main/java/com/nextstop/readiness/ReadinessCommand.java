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
@Table(name = "readiness_command", uniqueConstraints = @UniqueConstraint(
        name = "uk_readiness_command",
        columnNames = {"readiness_id", "command_id"}))
class ReadinessCommand {
    @Id
    @GeneratedValue
    private UUID id;

    @Column(name = "readiness_id", nullable = false)
    private UUID readinessId;

    @Column(name = "command_id", nullable = false)
    private UUID commandId;

    @Column(name = "payload_hash", nullable = false, length = 64)
    private String payloadHash;

    @Column(name = "result_revision", nullable = false)
    private long resultRevision;

    @Column(nullable = false, length = 40)
    private String transition;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ReadinessCommand() {}

    ReadinessCommand(
            UUID readinessId,
            UUID commandId,
            String payloadHash,
            long resultRevision,
            TripReadiness.Transition transition
    ) {
        this.readinessId = readinessId;
        this.commandId = commandId;
        this.payloadHash = payloadHash;
        this.resultRevision = resultRevision;
        this.transition = transition.name();
        this.createdAt = Instant.now();
    }

    String getPayloadHash() { return payloadHash; }
}
