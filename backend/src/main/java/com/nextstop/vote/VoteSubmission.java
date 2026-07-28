package com.nextstop.vote;

import com.nextstop.room.TripMember;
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

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "vote_submission", uniqueConstraints = @UniqueConstraint(
        name = "uk_submission_round_member", columnNames = {"room_id", "member_id", "vote_round"}))
public class VoteSubmission {
    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "room_id", nullable = false)
    private TripRoom room;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private TripMember member;

    @Column(name = "vote_round", nullable = false)
    private int voteRound;

    @Column(name = "submitted_at", nullable = false)
    private Instant submittedAt;

    protected VoteSubmission() {}

    public VoteSubmission(TripRoom room, TripMember member, int voteRound) {
        this.room = room;
        this.member = member;
        this.voteRound = voteRound;
        this.submittedAt = Instant.now();
    }

    public TripMember getMember() { return member; }
    public Instant getSubmittedAt() { return submittedAt; }
}
