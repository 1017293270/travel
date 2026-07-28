package com.nextstop.catalog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "province")
public class Province {
    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, unique = true, length = 12)
    private String adcode;

    @Column(nullable = false, length = 40)
    private String name;

    @Column(name = "short_name", nullable = false, length = 20)
    private String shortName;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    protected Province() {}

    public Province(String adcode, String name, String shortName, int sortOrder) {
        this.adcode = adcode;
        this.name = name;
        this.shortName = shortName;
        this.sortOrder = sortOrder;
    }

    public UUID getId() { return id; }
    public String getAdcode() { return adcode; }
    public String getName() { return name; }
    public String getShortName() { return shortName; }
    public int getSortOrder() { return sortOrder; }

    /**
     * Applies provider-owned directory fields without replacing the curated
     * short display name already stored by an editor.
     */
    public void updateDirectory(String name, int sortOrder) {
        this.name = name;
        this.sortOrder = sortOrder;
    }
}
