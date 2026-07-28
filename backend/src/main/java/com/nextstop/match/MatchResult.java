package com.nextstop.match;

import com.nextstop.room.TripRoom;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "match_result", uniqueConstraints = @UniqueConstraint(
        name = "uk_match_room_round", columnNames = {"room_id", "vote_round"}))
public class MatchResult {
    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "room_id", nullable = false)
    private TripRoom room;

    @Column(name = "vote_round", nullable = false)
    private int voteRound;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "ranked_json", nullable = false, columnDefinition = "jsonb")
    private String rankedJson;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected MatchResult() {}

    public MatchResult(TripRoom room, int voteRound, String rankedJson) {
        this.room = room;
        this.voteRound = voteRound;
        this.rankedJson = rankedJson;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getRankedJson() { return rankedJson; }
    public Instant getCreatedAt() { return createdAt; }

    public void updateRankedJson(String rankedJson) {
        if (rankedJson == null || rankedJson.isBlank()) {
            throw new IllegalArgumentException("Ranked match JSON must not be blank");
        }
        this.rankedJson = rankedJson;
    }
}
