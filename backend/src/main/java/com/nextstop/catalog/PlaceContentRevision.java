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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "place_content_revision")
public class PlaceContentRevision {
    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "place_id", nullable = false)
    private Place place;

    @Column(nullable = false, length = 30)
    private String authorType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ContentStatus status;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "content_json", nullable = false, columnDefinition = "jsonb")
    private String contentJson;

    @Column(name = "source_refs_json", columnDefinition = "jsonb")
    @JdbcTypeCode(SqlTypes.JSON)
    private String sourceRefsJson;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected PlaceContentRevision() {}

    public PlaceContentRevision(
            Place place,
            String authorType,
            ContentStatus status,
            String contentJson,
            String sourceRefsJson,
            Instant createdAt
    ) {
        this.place = place;
        this.authorType = authorType;
        this.status = status;
        this.contentJson = contentJson;
        this.sourceRefsJson = sourceRefsJson;
        this.createdAt = createdAt;
    }

    public UUID getId() { return id; }
    public UUID getPlaceId() { return place.getId(); }
    public Place getPlace() { return place; }
    public String getAuthorType() { return authorType; }
    public ContentStatus getStatus() { return status; }
    public String getContentJson() { return contentJson; }
    public String getSourceRefsJson() { return sourceRefsJson; }
    public Instant getCreatedAt() { return createdAt; }
}
