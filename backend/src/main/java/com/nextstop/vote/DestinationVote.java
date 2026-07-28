package com.nextstop.vote;

import com.nextstop.catalog.City;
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
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "destination_vote", uniqueConstraints = @UniqueConstraint(
        name = "uk_vote_round_member_city", columnNames = {"room_id", "member_id", "city_id", "vote_round"}))
public class DestinationVote {
    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "room_id", nullable = false)
    private TripRoom room;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private TripMember member;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "city_id", nullable = false)
    private City city;

    @Column(name = "vote_round", nullable = false)
    private int voteRound;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private VotePreference preference;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected DestinationVote() {}

    public DestinationVote(
            TripRoom room,
            TripMember member,
            City city,
            int voteRound,
            VotePreference preference
    ) {
        this.room = room;
        this.member = member;
        this.city = city;
        this.voteRound = voteRound;
        update(preference);
    }

    public UUID getId() { return id; }
    public TripMember getMember() { return member; }
    public City getCity() { return city; }
    public VotePreference getPreference() { return preference; }

    public void update(VotePreference preference) {
        this.preference = preference;
        this.updatedAt = Instant.now();
    }
}
