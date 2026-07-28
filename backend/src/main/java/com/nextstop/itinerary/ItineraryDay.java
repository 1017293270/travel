package com.nextstop.itinerary;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "itinerary_day")
public class ItineraryDay {
    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "itinerary_id", nullable = false)
    private ItineraryVersion itinerary;

    @Column(name = "day_number", nullable = false)
    private int dayNumber;

    @Column(nullable = false)
    private LocalDate date;

    @Column(length = 160)
    private String theme;

    @Column(name = "estimated_cost", precision = 12, scale = 2)
    private BigDecimal estimatedCost;

    @Column(name = "rainy_day_alternative", columnDefinition = "text")
    private String rainyDayAlternative;

    @OneToMany(mappedBy = "day", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder asc")
    private List<ItineraryItem> items = new ArrayList<>();

    protected ItineraryDay() {}

    public ItineraryDay(
            ItineraryVersion itinerary,
            int dayNumber,
            LocalDate date,
            String theme,
            BigDecimal estimatedCost,
            String rainyDayAlternative
    ) {
        this.itinerary = itinerary;
        this.dayNumber = dayNumber;
        this.date = date;
        this.theme = theme;
        this.estimatedCost = estimatedCost;
        this.rainyDayAlternative = rainyDayAlternative;
    }

    public UUID getId() { return id; }
    public int getDayNumber() { return dayNumber; }
    public LocalDate getDate() { return date; }
    public String getTheme() { return theme; }
    public BigDecimal getEstimatedCost() { return estimatedCost; }
    public String getRainyDayAlternative() { return rainyDayAlternative; }
    public List<ItineraryItem> getItems() { return items; }

    public void addItem(ItineraryItem item) {
        items.add(item);
    }
}
