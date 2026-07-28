package com.nextstop.job;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "sync_job")
public class SyncJob {
    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, length = 60)
    private String type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private SyncJobStatus status;

    @Column(name = "payload_json", nullable = false, columnDefinition = "text")
    private String payloadJson;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "max_attempts", nullable = false)
    private int maxAttempts;

    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;

    @Column(name = "last_error", columnDefinition = "text")
    private String lastError;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected SyncJob() {}

    public SyncJob(String type, String payloadJson) {
        this.type = type;
        this.payloadJson = payloadJson;
        this.status = SyncJobStatus.QUEUED;
        this.maxAttempts = 3;
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
    }

    public UUID getId() { return id; }
    public String getType() { return type; }
    public SyncJobStatus getStatus() { return status; }
    public String getPayloadJson() { return payloadJson; }
    public int getAttempts() { return attempts; }
    public int getMaxAttempts() { return maxAttempts; }
    public Instant getNextAttemptAt() { return nextAttemptAt; }
    public String getLastError() { return lastError; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public boolean canRetryManually() {
        return status == SyncJobStatus.NEEDS_MANUAL_RETRY;
    }

    public void retry() {
        if (!canRetryManually()) {
            throw new IllegalStateException("Only jobs awaiting manual retry can be retried");
        }
        status = SyncJobStatus.QUEUED;
        attempts = 0;
        nextAttemptAt = null;
        lastError = null;
        updatedAt = Instant.now();
    }

    public void running() {
        status = SyncJobStatus.RUNNING;
        attempts++;
        updatedAt = Instant.now();
    }

    public void succeed() {
        status = SyncJobStatus.SUCCEEDED;
        nextAttemptAt = null;
        lastError = null;
        updatedAt = Instant.now();
    }

    public void fail(String error) {
        lastError = error == null || error.isBlank() ? "同步失败" : error;
        updatedAt = Instant.now();
        if (attempts >= maxAttempts) {
            status = SyncJobStatus.NEEDS_MANUAL_RETRY;
            nextAttemptAt = null;
        } else {
            status = SyncJobStatus.RETRY_WAIT;
            long delaySeconds = Math.min(900, 30L * (1L << Math.max(attempts - 1, 0)));
            nextAttemptAt = updatedAt.plusSeconds(delaySeconds);
        }
    }

    public void deferForLock() {
        status = SyncJobStatus.RETRY_WAIT;
        attempts = Math.max(0, attempts - 1);
        nextAttemptAt = Instant.now().plusSeconds(20);
        updatedAt = Instant.now();
    }

    public void recoverStaleRun() {
        if (status != SyncJobStatus.RUNNING) return;
        lastError = "服务重启或任务租约超时，已自动恢复";
        updatedAt = Instant.now();
        if (attempts >= maxAttempts) {
            status = SyncJobStatus.NEEDS_MANUAL_RETRY;
            nextAttemptAt = null;
        } else {
            status = SyncJobStatus.RETRY_WAIT;
            nextAttemptAt = updatedAt.plusSeconds(5);
        }
    }
}
