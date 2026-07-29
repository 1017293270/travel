package com.nextstop.readiness;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "readiness_audit")
class ReadinessAudit {
    @Id
    private UUID id;

    @Column(name = "readiness_id", nullable = false)
    private UUID readinessId;

    @Column(name = "actor_member_id")
    private UUID actorMemberId;

    @Column(nullable = false, length = 80)
    private String action;

    @Column(name = "target_type", length = 40)
    private String targetType;

    @Column(name = "target_id", length = 160)
    private String targetId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "details_json", nullable = false)
    private Map<String, Object> details;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ReadinessAudit() {}

    ReadinessAudit(
            UUID readinessId,
            UUID actorMemberId,
            String action,
            String targetType,
            String targetId,
            Map<String, Object> details
    ) {
        this.id = UUID.randomUUID();
        this.readinessId = readinessId;
        this.actorMemberId = actorMemberId;
        this.action = action;
        this.targetType = targetType;
        this.targetId = targetId;
        this.details = Map.copyOf(details);
        this.createdAt = Instant.now();
    }
}
