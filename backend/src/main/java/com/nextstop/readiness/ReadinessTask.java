package com.nextstop.readiness;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;

import static com.nextstop.readiness.TripReadiness.TaskInput;
import static com.nextstop.readiness.TripReadiness.TaskStatus;

@Entity
@Table(name = "readiness_task")
class ReadinessTask {
    @Id
    private UUID id;

    @Column(name = "readiness_id", nullable = false)
    private UUID readinessId;

    @Column(nullable = false, length = 160)
    private String title;

    @Column(length = 2000)
    private String notes;

    @Column(name = "assignee_member_id")
    private UUID assigneeMemberId;

    @Column(name = "due_at")
    private OffsetDateTime dueAt;

    @Column(name = "anchor_id")
    private UUID anchorId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private TaskStatus status;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "deleted_at")
    private Instant deletedAt;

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

    protected ReadinessTask() {}

    ReadinessTask(UUID readinessId, UUID actorMemberId, TaskInput input) {
        id = input.id() == null ? UUID.randomUUID() : input.id();
        this.readinessId = readinessId;
        createdByMemberId = actorMemberId;
        createdAt = Instant.now();
        apply(actorMemberId, input);
    }

    UUID getId() { return id; }
    UUID getReadinessId() { return readinessId; }
    String getTitle() { return title; }
    String getNotes() { return notes; }
    UUID getAssigneeMemberId() { return assigneeMemberId; }
    OffsetDateTime getDueAt() { return dueAt; }
    UUID getAnchorId() { return anchorId; }
    TaskStatus getStatus() { return status; }
    int getSortOrder() { return sortOrder; }
    boolean isDeleted() { return deletedAt != null; }
    UUID getCreatedByMemberId() { return createdByMemberId; }
    UUID getUpdatedByMemberId() { return updatedByMemberId; }
    long getVersion() { return version; }
    Instant getUpdatedAt() { return updatedAt; }

    void apply(UUID actorMemberId, TaskInput input) {
        title = input.title();
        notes = input.notes();
        assigneeMemberId = input.assigneeMemberId();
        dueAt = input.dueAt();
        anchorId = input.anchorId();
        status = input.status() == null ? TaskStatus.OPEN : input.status();
        completedAt = status == TaskStatus.DONE || status == TaskStatus.WAIVED
                ? Instant.now()
                : null;
        sortOrder = input.sortOrder() == null ? 0 : input.sortOrder();
        updatedByMemberId = actorMemberId;
        updatedAt = Instant.now();
    }

    void delete(UUID actorMemberId) {
        deletedAt = Instant.now();
        updatedByMemberId = actorMemberId;
        updatedAt = Instant.now();
    }

    void restore(UUID actorMemberId) {
        deletedAt = null;
        updatedByMemberId = actorMemberId;
        updatedAt = Instant.now();
    }
}
