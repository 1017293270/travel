package com.nextstop.catalog;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface CityRepository extends JpaRepository<City, UUID> {
    @EntityGraph(attributePaths = "province")
    @Query("""
            select c from City c
            where (:provinceId is null or c.province.id = :provinceId)
              and (:query is null or lower(c.name) like
                   lower(concat('%', cast(:query as string), '%')))
            order by c.name
            """)
    Page<City> search(UUID provinceId, String query, Pageable pageable);

    @EntityGraph(attributePaths = "province")
    Optional<City> findByAdcode(String adcode);
}
