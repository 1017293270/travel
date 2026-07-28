package com.nextstop.catalog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "trusted_domain")
public class TrustedDomain {
    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, unique = true, length = 255)
    private String domain;

    @Column(name = "city_id")
    private UUID cityId;

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected TrustedDomain() {}

    public TrustedDomain(String domain, UUID cityId) {
        this.domain = domain.toLowerCase();
        this.cityId = cityId;
        this.enabled = true;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getDomain() { return domain; }
    public UUID getCityId() { return cityId; }
    public boolean isEnabled() { return enabled; }
}
