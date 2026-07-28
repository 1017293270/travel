package com.nextstop.room;

import com.nextstop.common.StringListJsonConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "member_preference")
public class MemberPreference {
    @Id
    @GeneratedValue
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false, unique = true)
    private TripMember member;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Pace pace;

    @Convert(converter = StringListJsonConverter.class)
    @Column(name = "interests_json", nullable = false, columnDefinition = "text")
    private List<String> interests;

    @Column(nullable = false)
    private boolean completed;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected MemberPreference() {}

    public MemberPreference(TripMember member, Pace pace, List<String> interests) {
        this.member = member;
        update(pace, interests);
    }

    public Pace getPace() { return pace; }
    public List<String> getInterests() { return List.copyOf(interests); }
    public boolean isCompleted() { return completed; }

    public void update(Pace pace, List<String> interests) {
        this.pace = pace;
        this.interests = List.copyOf(interests);
        this.completed = true;
        this.updatedAt = Instant.now();
    }
}
