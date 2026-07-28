package com.nextstop.catalog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "place_photo")
public class PlacePhoto {
    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "place_id", nullable = false)
    private Place place;

    @Column(nullable = false, length = 1000)
    private String url;

    @Column(nullable = false, length = 40)
    private String source;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    protected PlacePhoto() {}

    public PlacePhoto(Place place, String url, String source, int sortOrder) {
        this.place = place;
        this.url = url;
        this.source = source;
        this.sortOrder = sortOrder;
    }

    public UUID getId() { return id; }
    public UUID getPlaceId() { return place.getId(); }
    public String getUrl() { return url; }
    public String getSource() { return source; }
    public int getSortOrder() { return sortOrder; }
}
