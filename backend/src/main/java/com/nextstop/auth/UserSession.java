package com.nextstop.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.Duration;
import java.util.UUID;

@Entity
@Table(name = "user_session")
public class UserSession {
    @Id
    @GeneratedValue
    private UUID id;

    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "last_seen_at", nullable = false)
    private Instant lastSeenAt;

    protected UserSession() {}

    public UserSession(String tokenHash) {
        this.tokenHash = tokenHash;
        this.createdAt = Instant.now();
        this.lastSeenAt = this.createdAt;
    }

    public UUID getId() {
        return id;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getLastSeenAt() {
        return lastSeenAt;
    }

    public void touchIfOlderThan(Duration interval) {
        Instant now = Instant.now();
        if (lastSeenAt.isBefore(now.minus(interval))) {
            lastSeenAt = now;
        }
    }
}
