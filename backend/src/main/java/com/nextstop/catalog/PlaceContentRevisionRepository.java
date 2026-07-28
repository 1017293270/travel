package com.nextstop.catalog;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PlaceContentRevisionRepository
        extends JpaRepository<PlaceContentRevision, UUID> {

    Optional<PlaceContentRevision>
            findFirstByPlaceIdAndAuthorTypeOrderByCreatedAtDesc(
                    UUID placeId,
                    String authorType
            );

    @Query("""
            select revision from PlaceContentRevision revision
            where revision.place.id in :placeIds
              and revision.authorType = :authorType
              and revision.createdAt = (
                  select max(candidate.createdAt)
                  from PlaceContentRevision candidate
                  where candidate.place.id = revision.place.id
                    and candidate.authorType = :authorType
              )
            """)
    List<PlaceContentRevision> findLatestForPlaces(
            Collection<UUID> placeIds,
            String authorType
    );
}
