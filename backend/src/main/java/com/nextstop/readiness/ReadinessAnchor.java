package com.nextstop.readiness;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static com.nextstop.readiness.TripReadiness.AnchorInput;
import static com.nextstop.readiness.TripReadiness.AnchorKind;
import static com.nextstop.readiness.TripReadiness.AnchorSource;
import static com.nextstop.readiness.TripReadiness.AnchorStatus;

@Entity
@Table(name = "readiness_anchor")
class ReadinessAnchor {
    @Id
    private UUID id;

    @Column(name = "readiness_id", nullable = false)
    private UUID readinessId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private AnchorKind kind;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private AnchorStatus status;

    @Column(nullable = false, length = 160)
    private String title;

    @Column(name = "starts_at")
    private OffsetDateTime startsAt;

    @Column(name = "ends_at")
    private OffsetDateTime endsAt;

    @Column(length = 240)
    private String location;

    @Column(name = "booking_reference", length = 160)
    private String bookingReference;

    @Column(name = "remind_at")
    private OffsetDateTime remindAt;

    @Column(length = 2000)
    private String notes;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "details_json", nullable = false)
    private Map<String, String> details = new LinkedHashMap<>();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private AnchorSource source;

    @Column(name = "created_by_member_id", nullable = false)
    private UUID createdByMemberId;

    @Column(name = "updated_by_member_id", nullable = false)
    private UUID updatedByMemberId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected ReadinessAnchor() {}

    ReadinessAnchor(
            UUID readinessId,
            UUID actorMemberId,
            AnchorInput input,
            AnchorSource source
    ) {
        this.id = input.id() == null ? UUID.randomUUID() : input.id();
        this.readinessId = readinessId;
        this.createdByMemberId = actorMemberId;
        this.createdAt = Instant.now();
        this.source = source;
        apply(actorMemberId, input);
    }

    UUID getId() { return id; }
    UUID getReadinessId() { return readinessId; }
    AnchorKind getKind() { return kind; }
    AnchorStatus getStatus() { return status; }
    String getTitle() { return title; }
    OffsetDateTime getStartsAt() { return startsAt; }
    OffsetDateTime getEndsAt() { return endsAt; }
    String getLocation() { return location; }
    String getBookingReference() { return bookingReference; }
    OffsetDateTime getRemindAt() { return remindAt; }
    String getNotes() { return notes; }
    Map<String, String> getDetails() { return Map.copyOf(details); }
    AnchorSource getSource() { return source; }
    UUID getCreatedByMemberId() { return createdByMemberId; }
    UUID getUpdatedByMemberId() { return updatedByMemberId; }
    long getVersion() { return version; }
    Instant getUpdatedAt() { return updatedAt; }

    void apply(UUID actorMemberId, AnchorInput input) {
        this.kind = input.kind() == null ? AnchorKind.OTHER : input.kind();
        this.title = input.title();
        this.startsAt = input.startsAt();
        this.endsAt = input.endsAt();
        this.location = input.location();
        this.bookingReference = input.bookingReference();
        this.remindAt = input.remindAt();
        this.notes = input.notes();
        this.details = input.details() == null
                ? new LinkedHashMap<>()
                : new LinkedHashMap<>(input.details());
        this.status = input.status() == null
                ? AnchorStatus.PLANNED
                : input.status();
        this.updatedByMemberId = actorMemberId;
        this.updatedAt = Instant.now();
    }

    void retire(UUID actorMemberId) {
        status = AnchorStatus.CANCELLED;
        updatedByMemberId = actorMemberId;
        updatedAt = Instant.now();
    }
}
