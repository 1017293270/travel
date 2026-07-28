package com.nextstop.catalog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "place_source_snapshot")
public class PlaceSourceSnapshot {
    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "place_id", nullable = false)
    private Place place;

    @Column(nullable = false, length = 40)
    private String provider;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "raw_payload", nullable = false, columnDefinition = "jsonb")
    private String rawPayload;

    @Column(name = "fetched_at", nullable = false)
    private Instant fetchedAt;

    protected PlaceSourceSnapshot() {}

    /**
     * Stores only the normalized provider response assembled by our application.
     * The web-verification flow must never pass fetched page bodies into this value.
     */
    public PlaceSourceSnapshot(
            Place place,
            String provider,
            String normalizedPayload,
            Instant fetchedAt
    ) {
        this.place = place;
        this.provider = provider;
        this.rawPayload = normalizedPayload;
        this.fetchedAt = fetchedAt;
    }

    public UUID getId() { return id; }
    public UUID getPlaceId() { return place.getId(); }
    public Place getPlace() { return place; }
    public String getProvider() { return provider; }
    public String getRawPayload() { return rawPayload; }
    public Instant getFetchedAt() { return fetchedAt; }
}
