package com.nextstop.ai;

import com.nextstop.room.TripMember;
import com.nextstop.room.TripRoom;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ai_run")
public class AiRun {
    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "room_id", nullable = false)
    private TripRoom room;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private TripMember member;

    @Column(nullable = false, length = 40)
    private String type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AiRunStatus status;

    @Column(nullable = false, length = 40)
    private String provider;

    @Column(length = 120)
    private String model;

    @Column(name = "provider_request_id", length = 160)
    private String providerRequestId;

    @Column(nullable = false)
    private int progress;

    @Column(length = 500)
    private String message;

    @Column(columnDefinition = "text")
    private String error;

    @Column(name = "itinerary_id")
    private UUID itineraryId;

    @Column(name = "input_tokens")
    private Integer inputTokens;

    @Column(name = "output_tokens")
    private Integer outputTokens;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Version
    private long version;

    protected AiRun() {}

    public AiRun(TripRoom room, TripMember member, String type) {
        this.room = room;
        this.member = member;
        this.type = type;
        this.status = AiRunStatus.QUEUED;
        this.provider = "unconfigured";
        this.progress = 0;
        this.message = "已进入生成队列";
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
    }

    public UUID getId() { return id; }
    public TripRoom getRoom() { return room; }
    public TripMember getMember() { return member; }
    public String getType() { return type; }
    public AiRunStatus getStatus() { return status; }
    public String getProvider() { return provider; }
    public String getModel() { return model; }
    public int getProgress() { return progress; }
    public String getMessage() { return message; }
    public String getError() { return error; }
    public UUID getItineraryId() { return itineraryId; }
    public Integer getInputTokens() { return inputTokens; }
    public Integer getOutputTokens() { return outputTokens; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void running(AiPlanner planner) {
        if (status != AiRunStatus.QUEUED) {
            throw new IllegalStateException("Only queued AI runs can start");
        }
        this.status = AiRunStatus.RUNNING;
        this.provider = planner.provider();
        this.model = planner.model();
        this.progress = 15;
        this.message = "正在整理旅行信息";
        this.startedAt = Instant.now();
        this.updatedAt = startedAt;
    }

    public void progress(int value, String message) {
        if (status.terminal()) return;
        this.progress = Math.max(this.progress, Math.min(value, 99));
        this.message = message;
        this.updatedAt = Instant.now();
    }

    public void succeed(
            UUID itineraryId,
            String providerRequestId,
            Integer inputTokens,
            Integer outputTokens
    ) {
        if (status != AiRunStatus.RUNNING) {
            throw new IllegalStateException("Only running AI runs can succeed");
        }
        this.status = AiRunStatus.SUCCEEDED;
        this.progress = 100;
        this.message = "行程草稿已生成";
        this.itineraryId = itineraryId;
        this.providerRequestId = providerRequestId;
        this.inputTokens = inputTokens;
        this.outputTokens = outputTokens;
        this.completedAt = Instant.now();
        this.updatedAt = completedAt;
    }

    public void fail(String error) {
        if (status.terminal()) return;
        this.status = AiRunStatus.FAILED;
        this.error = error == null || error.isBlank() ? "AI 生成失败" : error;
        this.message = "生成失败";
        this.completedAt = Instant.now();
        this.updatedAt = completedAt;
    }

    public void cancel() {
        if (status.terminal()) return;
        this.status = AiRunStatus.CANCELLED;
        this.message = "任务已取消";
        this.completedAt = Instant.now();
        this.updatedAt = completedAt;
    }
}
