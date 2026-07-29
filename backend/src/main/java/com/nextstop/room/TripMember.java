package com.nextstop.room;

import com.nextstop.auth.UserSession;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "trip_member", uniqueConstraints = @UniqueConstraint(
        name = "uk_member_room_session", columnNames = {"room_id", "session_id"}))
public class TripMember {
    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "room_id", nullable = false)
    private TripRoom room;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false)
    private UserSession session;

    @Column(name = "display_name", nullable = false, length = 40)
    private String displayName;

    @Column(name = "departure_city", nullable = false, length = 80)
    private String departureCity;

    @Column(nullable = false, length = 16)
    private String color;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MemberRole role;

    @Column(name = "joined_at", nullable = false)
    private Instant joinedAt;

    @Version
    private long version;

    @OneToOne(mappedBy = "member", cascade = CascadeType.ALL, orphanRemoval = true)
    private MemberPreference preference;

    protected TripMember() {}

    public TripMember(
            TripRoom room,
            UserSession session,
            String displayName,
            String departureCity,
            String color,
            MemberRole role
    ) {
        this.room = room;
        this.session = session;
        this.displayName = displayName;
        this.departureCity = departureCity;
        this.color = color;
        this.role = role;
        this.joinedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public TripRoom getRoom() { return room; }
    public UserSession getSession() { return session; }
    public String getDisplayName() { return displayName; }
    public String getDepartureCity() { return departureCity; }
    public String getColor() { return color; }
    public MemberRole getRole() { return role; }
    public Instant getJoinedAt() { return joinedAt; }
    public MemberPreference getPreference() { return preference; }

    public boolean preferencesCompleted() {
        return preference != null && preference.isCompleted();
    }

    public void savePreference(Pace pace, java.util.List<String> interests) {
        if (preference == null) {
            preference = new MemberPreference(this, pace, interests);
        } else {
            preference.update(pace, interests);
        }
    }

    public void rename(String nextDisplayName) {
        String normalized = nextDisplayName == null ? "" : nextDisplayName.trim();
        if (normalized.isBlank() || normalized.length() > 40) {
            throw new IllegalArgumentException("昵称需为 1–40 个字符");
        }
        this.displayName = normalized;
    }
}
