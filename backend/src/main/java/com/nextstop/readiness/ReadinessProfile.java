package com.nextstop.readiness;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "readiness_profile", uniqueConstraints = @UniqueConstraint(
        name = "uk_readiness_profile_member",
        columnNames = {"readiness_id", "member_id"}))
class ReadinessProfile {
    @Id
    @GeneratedValue
    private UUID id;

    @Column(name = "readiness_id", nullable = false)
    private UUID readinessId;

    @Column(name = "member_id", nullable = false)
    private UUID memberId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "constraints_json", nullable = false)
    private Map<String, String> constraints = new LinkedHashMap<>();

    @Column(name = "updated_by_member_id", nullable = false)
    private UUID updatedByMemberId;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected ReadinessProfile() {}

    ReadinessProfile(UUID readinessId, UUID memberId, Map<String, String> constraints) {
        this.readinessId = readinessId;
        this.memberId = memberId;
        update(memberId, constraints);
    }

    UUID getMemberId() { return memberId; }

    Map<String, String> getConstraints() {
        return Map.copyOf(constraints);
    }

    void update(UUID memberId, Map<String, String> nextConstraints) {
        constraints = nextConstraints == null
                ? new LinkedHashMap<>()
                : new LinkedHashMap<>(nextConstraints);
        updatedByMemberId = memberId;
        updatedAt = Instant.now();
    }
}
