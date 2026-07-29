package com.nextstop.readiness;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "trip_readiness")
class ReadinessState {
    @Id
    @GeneratedValue
    private UUID id;

    @Column(name = "room_id", nullable = false, unique = true)
    private UUID roomId;

    @Column(nullable = false)
    private long revision;

    @Column(name = "planning_input_version", nullable = false)
    private long planningInputVersion;

    @Column(name = "facts_hash", nullable = false, length = 64)
    private String factsHash;

    @Column(name = "final_destination_city_id")
    private UUID finalDestinationCityId;

    @Column(name = "final_destination_match_round")
    private Integer finalDestinationMatchRound;

    @Column(name = "final_destination_fingerprint", length = 128)
    private String finalDestinationFingerprint;

    @Column(name = "approved_itinerary_id")
    private UUID approvedItineraryId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected ReadinessState() {}

    ReadinessState(UUID roomId, String initialFactsHash) {
        this.roomId = roomId;
        this.factsHash = initialFactsHash;
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
    }

    UUID getId() { return id; }
    UUID getRoomId() { return roomId; }
    long getRevision() { return revision; }
    long getPlanningInputVersion() { return planningInputVersion; }
    String getFactsHash() { return factsHash; }
    UUID getFinalDestinationCityId() { return finalDestinationCityId; }
    UUID getApprovedItineraryId() { return approvedItineraryId; }

    boolean hasFinalDestination(UUID cityId, int matchRound, String fingerprint) {
        return cityId.equals(finalDestinationCityId)
                && Integer.valueOf(matchRound).equals(finalDestinationMatchRound)
                && java.util.Objects.equals(fingerprint, finalDestinationFingerprint);
    }

    void advanceRevision() {
        revision += 1;
        updatedAt = Instant.now();
    }

    void finalizeDestination(UUID cityId, int matchRound, String fingerprint) {
        finalDestinationCityId = cityId;
        finalDestinationMatchRound = matchRound;
        finalDestinationFingerprint = fingerprint;
        updatedAt = Instant.now();
    }

    void changePlanningFacts(String newFactsHash) {
        planningInputVersion += 1;
        factsHash = newFactsHash;
        updatedAt = Instant.now();
    }

    void approveItinerary(UUID itineraryId) {
        approvedItineraryId = itineraryId;
        updatedAt = Instant.now();
    }
}
