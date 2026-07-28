package com.nextstop.catalog;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.UUID;
import java.util.List;
import java.util.Optional;

public interface PlaceRepository extends JpaRepository<Place, UUID> {
    @EntityGraph(attributePaths = "city")
    @Query("select place from Place place where place.id = :id")
    Optional<Place> findWithCityById(UUID id);

    @EntityGraph(attributePaths = "city")
    List<Place> findTop100ByCityIdAndStatusNotOrderByRatingDesc(
            UUID cityId,
            ContentStatus status
    );

    Optional<Place> findByProviderAndProviderPlaceId(String provider, String providerPlaceId);

    long countByCityId(UUID cityId);

    @EntityGraph(attributePaths = "city")
    @Query("""
            select p from Place p
            where p.city.id = :cityId
              and (:category is null or p.category = :category)
              and p.status <> com.nextstop.catalog.ContentStatus.DISABLED
            order by p.rating desc nulls last, p.name
            """)
    Page<Place> findForCity(UUID cityId, PlaceCategory category, Pageable pageable);

    @EntityGraph(attributePaths = "city")
    @Query("""
            select p from Place p
            where (:status is null or p.status = :status)
              and (:query is null or lower(p.name) like
                   lower(concat('%', cast(:query as string), '%')))
            order by p.fetchedAt desc
            """)
    Page<Place> adminSearch(ContentStatus status, String query, Pageable pageable);
}
