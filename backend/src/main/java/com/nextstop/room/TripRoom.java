package com.nextstop.room;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "trip_room")
public class TripRoom {
    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, unique = true, length = 8)
    private String code;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(nullable = false)
    private int budget;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RoomStatus status;

    @Column(name = "created_by_session_id", nullable = false)
    private UUID createdBySessionId;

    @Column(name = "vote_round", nullable = false)
    private int voteRound;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    @OneToMany(mappedBy = "room", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("joinedAt asc")
    private List<TripMember> members = new ArrayList<>();

    protected TripRoom() {}

    public TripRoom(
            String code,
            String name,
            LocalDate startDate,
            LocalDate endDate,
            int budget,
            UUID createdBySessionId
    ) {
        this.code = code;
        this.name = name;
        this.startDate = startDate;
        this.endDate = endDate;
        this.budget = budget;
        this.createdBySessionId = createdBySessionId;
        this.status = RoomStatus.WAITING;
        this.voteRound = 1;
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
    }

    public UUID getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public int getBudget() { return budget; }
    public RoomStatus getStatus() { return status; }
    public int getVoteRound() { return voteRound; }
    public List<TripMember> getMembers() { return members; }

    public void addMember(TripMember member) {
        members.add(member);
        refreshStatus();
        updatedAt = Instant.now();
    }

    public void refreshStatus() {
        status = members.size() < 2
                ? RoomStatus.WAITING
                : members.stream().allMatch(TripMember::preferencesCompleted)
                    ? RoomStatus.READY : RoomStatus.PREFERENCES;
        updatedAt = Instant.now();
    }

    public void nextVoteRound() {
        voteRound += 1;
        updatedAt = Instant.now();
    }
}
