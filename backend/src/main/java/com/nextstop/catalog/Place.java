package com.nextstop.catalog;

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

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "place", uniqueConstraints = @UniqueConstraint(
        name = "uk_place_provider_id", columnNames = {"provider", "provider_place_id"}))
public class Place {
    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "city_id", nullable = false)
    private City city;

    @Column(nullable = false, length = 30)
    private String provider;

    @Column(name = "provider_place_id", nullable = false, length = 120)
    private String providerPlaceId;

    @Column(nullable = false, length = 160)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private PlaceCategory category;

    @Column(length = 500)
    private String address;

    @Column(precision = 11, scale = 7)
    private BigDecimal longitude;

    @Column(precision = 10, scale = 7)
    private BigDecimal latitude;

    @Column(columnDefinition = "text")
    private String summary;

    @Column(name = "business_hours", columnDefinition = "text")
    private String businessHours;

    @Column(name = "ticket_price", precision = 10, scale = 2)
    private BigDecimal ticketPrice;

    @Column(precision = 3, scale = 2)
    private BigDecimal rating;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ContentStatus status;

    @Column(nullable = false, length = 40)
    private String source;

    @Column(name = "source_url", length = 1000)
    private String sourceUrl;

    @Column(name = "fetched_at", nullable = false)
    private Instant fetchedAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(nullable = false, precision = 4, scale = 3)
    private BigDecimal confidence;

    @Version
    private long version;

    protected Place() {}

    public Place(
            City city,
            String provider,
            String providerPlaceId,
            String name,
            PlaceCategory category,
            String source
    ) {
        this.city = city;
        this.provider = provider;
        this.providerPlaceId = providerPlaceId;
        this.name = name;
        this.category = category;
        this.source = source;
        this.status = ContentStatus.NEEDS_REVIEW;
        this.fetchedAt = Instant.now();
        this.expiresAt = fetchedAt.plusSeconds(604800);
        this.confidence = new BigDecimal("0.700");
    }

    public UUID getId() { return id; }
    public City getCity() { return city; }
    public String getProvider() { return provider; }
    public String getProviderPlaceId() { return providerPlaceId; }
    public String getName() { return name; }
    public PlaceCategory getCategory() { return category; }
    public String getAddress() { return address; }
    public BigDecimal getLongitude() { return longitude; }
    public BigDecimal getLatitude() { return latitude; }
    public String getSummary() { return summary; }
    public String getBusinessHours() { return businessHours; }
    public BigDecimal getTicketPrice() { return ticketPrice; }
    public BigDecimal getRating() { return rating; }
    public ContentStatus getStatus() { return status; }
    public String getSource() { return source; }
    public String getSourceUrl() { return sourceUrl; }
    public Instant getFetchedAt() { return fetchedAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public BigDecimal getConfidence() { return confidence; }
    public long getVersion() { return version; }

    public void edit(
            String summary,
            String businessHours,
            BigDecimal ticketPrice,
            ContentStatus status,
            String sourceUrl
    ) {
        this.summary = summary;
        this.businessHours = businessHours;
        this.ticketPrice = ticketPrice;
        this.status = status;
        this.sourceUrl = sourceUrl;
    }

    public void markStatus(ContentStatus status) {
        this.status = status;
    }

    public void refreshProviderFacts(
            String name,
            PlaceCategory category,
            String address,
            BigDecimal longitude,
            BigDecimal latitude,
            BigDecimal rating,
            BigDecimal providerAverageCost,
            String businessHours,
            String summary,
            Instant fetchedAt
    ) {
        this.name = name;
        this.category = category;
        this.address = address;
        this.longitude = longitude;
        this.latitude = latitude;
        this.rating = rating;
        // AMap business.cost is average commercial spend, not an attraction
        // ticket price. Keep ticketPrice untouched unless an audited source
        // explicitly provides admission pricing.
        this.businessHours = businessHours;
        if (this.summary == null || this.summary.isBlank()) {
            this.summary = summary;
        }
        this.fetchedAt = fetchedAt == null ? Instant.now() : fetchedAt;
        this.expiresAt = this.fetchedAt.plusSeconds(86_400);
        this.confidence = new BigDecimal("0.850");
    }

    public boolean isStale(Instant now) {
        return expiresAt.isBefore(now);
    }
}
