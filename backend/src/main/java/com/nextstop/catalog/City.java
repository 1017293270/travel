package com.nextstop.catalog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "city")
public class City {
    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "province_id", nullable = false)
    private Province province;

    @Column(nullable = false, unique = true, length = 12)
    private String adcode;

    @Column(nullable = false, length = 60)
    private String name;

    @Column(columnDefinition = "text")
    private String description;

    @Column(name = "image_url", length = 1000)
    private String imageUrl;

    @Column(name = "recommended_seasons", length = 100)
    private String recommendedSeasons;

    @Column(precision = 11, scale = 7)
    private BigDecimal longitude;

    @Column(precision = 10, scale = 7)
    private BigDecimal latitude;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected City() {}

    public City(
            Province province,
            String adcode,
            String name,
            BigDecimal longitude,
            BigDecimal latitude
    ) {
        this.province = province;
        this.adcode = adcode;
        this.name = name;
        this.longitude = longitude;
        this.latitude = latitude;
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public Province getProvince() { return province; }
    public String getAdcode() { return adcode; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public String getImageUrl() { return imageUrl; }
    public String getRecommendedSeasons() { return recommendedSeasons; }
    public BigDecimal getLongitude() { return longitude; }
    public BigDecimal getLatitude() { return latitude; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void updateEditorial(String description, String imageUrl, String recommendedSeasons) {
        this.description = description;
        this.imageUrl = imageUrl;
        this.recommendedSeasons = recommendedSeasons;
        this.updatedAt = Instant.now();
    }

    /**
     * Applies provider-owned directory fields. Editorial content deliberately
     * remains untouched when the administrative catalog is synchronized.
     */
    public void updateDirectory(
            Province province,
            String name,
            BigDecimal longitude,
            BigDecimal latitude,
            Instant fetchedAt
    ) {
        this.province = province;
        this.name = name;
        this.longitude = longitude;
        this.latitude = latitude;
        this.updatedAt = fetchedAt == null ? Instant.now() : fetchedAt;
    }
}
