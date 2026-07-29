package com.nextstop.itinerary;

import com.nextstop.catalog.City;
import com.nextstop.common.StringListJsonConverter;
import com.nextstop.room.TripRoom;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "itinerary_version")
public class ItineraryVersion {
    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "room_id", nullable = false)
    private TripRoom room;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "city_id", nullable = false)
    private City city;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ItineraryStatus status;

    @Column(columnDefinition = "text")
    private String summary;

    @Convert(converter = StringListJsonConverter.class)
    @Column(name = "assumptions_json", nullable = false, columnDefinition = "text")
    private List<String> assumptions = List.of();

    @Convert(converter = StringListJsonConverter.class)
    @Column(name = "risks_json", nullable = false, columnDefinition = "text")
    private List<String> risks = List.of();

    @Column(name = "created_by", nullable = false, length = 30)
    private String createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "source_planning_input_version")
    private Long sourcePlanningInputVersion;

    @Column(name = "source_readiness_fingerprint", length = 64)
    private String sourceReadinessFingerprint;

    @Enumerated(EnumType.STRING)
    @Column(name = "readiness_status", nullable = false, length = 30)
    private ItineraryReadinessStatus readinessStatus =
            ItineraryReadinessStatus.CURRENT;

    @Version
    private long version;

    @OneToMany(mappedBy = "itinerary", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("dayNumber asc")
    private List<ItineraryDay> days = new ArrayList<>();

    protected ItineraryVersion() {}

    public ItineraryVersion(
            TripRoom room,
            City city,
            String summary,
            List<String> assumptions,
            List<String> risks,
            String createdBy
    ) {
        this.room = room;
        this.city = city;
        this.status = ItineraryStatus.AI_DRAFT;
        this.summary = summary;
        this.assumptions = List.copyOf(assumptions == null ? List.of() : assumptions);
        this.risks = List.copyOf(risks == null ? List.of() : risks);
        this.createdBy = createdBy;
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
    }

    public UUID getId() { return id; }
    public TripRoom getRoom() { return room; }
    public City getCity() { return city; }
    public ItineraryStatus getStatus() { return status; }
    public String getSummary() { return summary; }
    public List<String> getAssumptions() { return List.copyOf(assumptions); }
    public List<String> getRisks() { return List.copyOf(risks); }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public List<ItineraryDay> getDays() { return days; }
    public long getVersion() { return version; }
    public Long getSourcePlanningInputVersion() { return sourcePlanningInputVersion; }
    public String getSourceReadinessFingerprint() {
        return sourceReadinessFingerprint;
    }
    public ItineraryReadinessStatus getReadinessStatus() { return readinessStatus; }

    public void addDay(ItineraryDay day) {
        days.add(day);
        updatedAt = Instant.now();
    }

    public void activate() {
        status = ItineraryStatus.ACTIVE;
        updatedAt = Instant.now();
    }

    public void archive() {
        status = ItineraryStatus.ARCHIVED;
        updatedAt = Instant.now();
    }

    public void updateSummary(String summary) {
        this.summary = summary;
        this.updatedAt = Instant.now();
    }

    public void capturePlanningFacts(long planningInputVersion, String factsHash) {
        this.sourcePlanningInputVersion = planningInputVersion;
        this.sourceReadinessFingerprint = factsHash;
        this.readinessStatus = ItineraryReadinessStatus.CURRENT;
        this.updatedAt = Instant.now();
    }

    public void markPlanningFactsStale() {
        this.readinessStatus = ItineraryReadinessStatus.STALE;
        this.updatedAt = Instant.now();
    }

    public boolean matchesPlanningFacts(long planningInputVersion, String factsHash) {
        return java.util.Objects.equals(
                        sourcePlanningInputVersion, planningInputVersion)
                && java.util.Objects.equals(sourceReadinessFingerprint, factsHash)
                && readinessStatus == ItineraryReadinessStatus.CURRENT;
    }
}
