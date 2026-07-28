package com.nextstop.catalog;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TrustedDomainRepository extends JpaRepository<TrustedDomain, UUID> {
    List<TrustedDomain> findAllByOrderByDomainAsc();
    Optional<TrustedDomain> findByDomainIgnoreCase(String domain);

    @Query("""
            select domain from TrustedDomain domain
            where domain.enabled = true
              and (domain.cityId is null or domain.cityId = :cityId)
            order by domain.cityId desc nulls last, domain.domain
            """)
    List<TrustedDomain> findEnabledForCity(UUID cityId);
}
