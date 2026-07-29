package com.nextstop.ai;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Supplier-neutral boundary for itinerary generation. Provider adapters (for
 * example MiniMax) implement this interface and never receive database access.
 */
public interface AiPlanner {
    String provider();

    String model();

    boolean configured();

    PlanDraft generate(PlanContext context);

    record PlanContext(
            String roomCode,
            UUID cityId,
            String cityName,
            LocalDate startDate,
            LocalDate endDate,
            int budget,
            List<MemberContext> members,
            List<PlaceFact> places,
            List<BookingAnchorContext> confirmedAnchors,
            long planningInputVersion,
            String planningFactsHash,
            WeatherContext weather,
            RouteMatrixContext routeMatrix,
            String adjustmentInstruction,
            BaseItineraryContext baseItinerary
    ) {
        public PlanContext(
                String roomCode,
                UUID cityId,
                String cityName,
                LocalDate startDate,
                LocalDate endDate,
                int budget,
                List<MemberContext> members,
                List<PlaceFact> places,
                WeatherContext weather,
                RouteMatrixContext routeMatrix,
                String adjustmentInstruction,
                BaseItineraryContext baseItinerary
        ) {
            this(
                    roomCode, cityId, cityName, startDate, endDate, budget,
                    members, places, List.of(), 0, null, weather, routeMatrix,
                    adjustmentInstruction, baseItinerary);
        }
    }

    record MemberContext(
            String departureCity,
            String pace,
            List<String> interests,
            java.util.Map<String, String> constraints
    ) {
        public MemberContext(
                String departureCity,
                String pace,
                List<String> interests
        ) {
            this(departureCity, pace, interests, java.util.Map.of());
        }
    }

    record PlaceFact(
            UUID id,
            String name,
            String category,
            String address,
            String businessHours,
            BigDecimal ticketPrice,
            String source,
            String sourceUrl,
            BigDecimal longitude,
            BigDecimal latitude
    ) {}

    record BookingAnchorContext(
            UUID id,
            String kind,
            String title,
            OffsetDateTime startsAt,
            OffsetDateTime endsAt,
            String location,
            java.util.Map<String, String> details
    ) {}

    record BaseItineraryContext(
            UUID id,
            String summary,
            List<BaseDayContext> days
    ) {}

    record WeatherContext(
            boolean providerConfigured,
            String status,
            CurrentWeatherContext current,
            List<ForecastDayContext> forecast,
            OffsetDateTime updatedAt,
            String sourceUrl
    ) {}

    record CurrentWeatherContext(
            String text,
            Integer temperature,
            Integer feelsLike,
            Integer humidity,
            String windDirection,
            String windScale,
            OffsetDateTime observedAt
    ) {}

    record ForecastDayContext(
            String date,
            String textDay,
            String textNight,
            Integer minimumTemperature,
            Integer maximumTemperature,
            String precipitation,
            String windDirection,
            String windScale
    ) {}

    /**
     * Provider-backed route evidence exposed to the AI. Every leg is
     * directional: the reverse journey must have its own entry.
     */
    record RouteMatrixContext(
            boolean providerConfigured,
            String status,
            String mode,
            List<RouteLegContext> legs,
            OffsetDateTime updatedAt,
            String sourceUrl
    ) {}

    record RouteLegContext(
            UUID originPlaceId,
            UUID destinationPlaceId,
            long distanceMeters,
            int durationMinutes
    ) {}

    record BaseDayContext(
            int dayNumber,
            LocalDate date,
            String theme,
            List<BaseItemContext> items
    ) {}

    record BaseItemContext(
            UUID placeId,
            LocalTime startTime,
            LocalTime endTime,
            String transportMode,
            Integer travelMinutes,
            BigDecimal estimatedCost
    ) {}

    record PlanDraft(
            String summary,
            List<String> assumptions,
            List<String> risks,
            List<DayDraft> days,
            String providerRequestId,
            Integer inputTokens,
            Integer outputTokens
    ) {}

    record DayDraft(
            int dayNumber,
            LocalDate date,
            String theme,
            BigDecimal estimatedCost,
            String rainyDayAlternative,
            List<ItemDraft> items
    ) {}

    record ItemDraft(
            UUID placeId,
            LocalTime startTime,
            LocalTime endTime,
            Integer suggestedDurationMinutes,
            String transportMode,
            Integer travelMinutes,
            BigDecimal estimatedCost,
            String reason,
            List<Citation> citations,
            List<String> risks
    ) {}

    record Citation(String title, String url) {}
}
