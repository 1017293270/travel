package com.nextstop.catalog;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface PlacePhotoRepository extends JpaRepository<PlacePhoto, UUID> {
    @Query("""
            select photo from PlacePhoto photo
            where photo.place.id = :placeId
            order by photo.sortOrder
            """)
    List<PlacePhoto> findByPlaceIdOrderBySortOrderAsc(
            @Param("placeId") UUID placeId);

    @Query("""
            select photo from PlacePhoto photo
            where photo.place.id in :placeIds
            order by photo.place.id, photo.sortOrder
            """)
    List<PlacePhoto> findForPlaces(List<UUID> placeIds);

    @Modifying(flushAutomatically = true)
    @Query("""
            delete from PlacePhoto photo
            where photo.place.id = :placeId
            """)
    int deleteByPlaceId(@Param("placeId") UUID placeId);
}
