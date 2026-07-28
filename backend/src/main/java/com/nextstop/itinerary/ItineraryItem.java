package com.nextstop.itinerary;

import com.nextstop.catalog.Place;
import com.nextstop.common.StringListJsonConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "itinerary_item")
public class ItineraryItem {
    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "day_id", nullable = false)
    private ItineraryDay day;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "place_id", nullable = false)
    private Place place;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    @Column(name = "suggested_duration_minutes")
    private Integer suggestedDurationMinutes;

    @Column(name = "transport_mode", length = 80)
    private String transportMode;

    @Column(name = "travel_minutes")
    private Integer travelMinutes;

    @Column(name = "estimated_cost", precision = 10, scale = 2)
    private BigDecimal estimatedCost;

    @Column(columnDefinition = "text")
    private String reason;

    @Convert(converter = StringListJsonConverter.class)
    @Column(name = "citations_json", nullable = false, columnDefinition = "text")
    private List<String> citations = List.of();

    @Convert(converter = StringListJsonConverter.class)
    @Column(name = "risks_json", nullable = false, columnDefinition = "text")
    private List<String> risks = List.of();

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    protected ItineraryItem() {}

    public ItineraryItem(
            ItineraryDay day,
            Place place,
            LocalTime startTime,
            LocalTime endTime,
            Integer suggestedDurationMinutes,
            String transportMode,
            Integer travelMinutes,
            BigDecimal estimatedCost,
            String reason,
            List<String> citations,
            List<String> risks,
            int sortOrder
    ) {
        this.day = day;
        this.place = place;
        this.startTime = startTime;
        this.endTime = endTime;
        this.suggestedDurationMinutes = suggestedDurationMinutes;
        this.transportMode = transportMode;
        this.travelMinutes = travelMinutes;
        this.estimatedCost = estimatedCost;
        this.reason = reason;
        this.citations = List.copyOf(citations == null ? List.of() : citations);
        this.risks = List.copyOf(risks == null ? List.of() : risks);
        this.sortOrder = sortOrder;
    }

    public UUID getId() { return id; }
    public Place getPlace() { return place; }
    public LocalTime getStartTime() { return startTime; }
    public LocalTime getEndTime() { return endTime; }
    public Integer getSuggestedDurationMinutes() { return suggestedDurationMinutes; }
    public String getTransportMode() { return transportMode; }
    public Integer getTravelMinutes() { return travelMinutes; }
    public BigDecimal getEstimatedCost() { return estimatedCost; }
    public String getReason() { return reason; }
    public List<String> getCitations() { return List.copyOf(citations); }
    public List<String> getRisks() { return List.copyOf(risks); }
}
