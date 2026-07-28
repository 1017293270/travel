package com.nextstop.itinerary;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ItineraryRepository extends JpaRepository<ItineraryVersion, UUID> {
    @EntityGraph(attributePaths = {"room", "city", "days"})
    List<ItineraryVersion> findByRoomIdOrderByCreatedAtDesc(UUID roomId);

    @EntityGraph(attributePaths = {"room", "city", "days"})
    @Query("select itinerary from ItineraryVersion itinerary where itinerary.id = :id")
    Optional<ItineraryVersion> findDetailedById(UUID id);

    List<ItineraryVersion> findByRoomIdAndStatus(UUID roomId, ItineraryStatus status);
}
