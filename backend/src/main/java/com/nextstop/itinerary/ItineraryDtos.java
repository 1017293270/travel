package com.nextstop.itinerary;

import com.nextstop.ai.AiRun;
import com.nextstop.ai.AiRunStatus;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotBlank;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public final class ItineraryDtos {
    private ItineraryDtos() {}

    public record GenerationRequest(UUID cityId) {}

    public record AdjustmentRequest(
            @NotBlank @Size(min = 2, max = 1000) String instruction
    ) {}

    public record UpdateRequest(
            @Size(max = 2000) String summary
    ) {}

    public record CitationDto(String title, String url) {}

    public record ItemDto(
            UUID id,
            UUID placeId,
            PlaceSummaryDto place,
            LocalTime startTime,
            LocalTime endTime,
            String transportMode,
            Integer travelMinutes,
            BigDecimal estimatedCost,
            String reason,
            List<CitationDto> citations,
            List<String> risks
    ) {
        static ItemDto from(ItineraryItem item) {
            return new ItemDto(
                    item.getId(),
                    item.getPlace().getId(),
                    new PlaceSummaryDto(
                            item.getPlace().getId(),
                            item.getPlace().getName(),
                            item.getPlace().getCategory().name()),
                    item.getStartTime(),
                    item.getEndTime(),
                    item.getTransportMode(),
                    item.getTravelMinutes(),
                    item.getEstimatedCost(),
                    item.getReason(),
                    item.getCitations().stream().map(url -> new CitationDto(null, url)).toList(),
                    item.getRisks()
            );
        }
    }

    public record PlaceSummaryDto(UUID id, String name, String category) {}

    public record DayDto(
            UUID id,
            int dayNumber,
            LocalDate date,
            String theme,
            List<ItemDto> items,
            BigDecimal estimatedCost,
            String rainyDayAlternative
    ) {
        static DayDto from(ItineraryDay day) {
            return new DayDto(
                    day.getId(), day.getDayNumber(), day.getDate(), day.getTheme(),
                    day.getItems().stream().map(ItemDto::from).toList(),
                    day.getEstimatedCost(), day.getRainyDayAlternative());
        }
    }

    public record ItineraryDto(
            UUID id,
            String roomCode,
            UUID cityId,
            CitySummaryDto city,
            ItineraryStatus status,
            String summary,
            List<String> assumptions,
            List<String> risks,
            List<DayDto> days,
            long version,
            Long planningInputVersion,
            String planningFactsHash,
            ItineraryReadinessStatus readinessStatus,
            boolean stale,
            Instant createdAt,
            Instant updatedAt
    ) {
        static ItineraryDto from(ItineraryVersion itinerary) {
            return new ItineraryDto(
                    itinerary.getId(),
                    itinerary.getRoom().getCode(),
                    itinerary.getCity().getId(),
                    new CitySummaryDto(
                            itinerary.getCity().getId(), itinerary.getCity().getName()),
                    itinerary.getStatus(),
                    itinerary.getSummary(),
                    itinerary.getAssumptions(),
                    itinerary.getRisks(),
                    itinerary.getDays().stream().map(DayDto::from).toList(),
                    itinerary.getVersion(),
                    itinerary.getSourcePlanningInputVersion(),
                    itinerary.getSourceReadinessFingerprint(),
                    itinerary.getReadinessStatus(),
                    itinerary.getReadinessStatus() == ItineraryReadinessStatus.STALE,
                    itinerary.getCreatedAt(),
                    itinerary.getUpdatedAt()
            );
        }
    }

    public record CitySummaryDto(UUID id, String name) {}

    public record AiJobDto(
            UUID id,
            AiRunStatus status,
            int progress,
            String message,
            UUID itineraryId,
            String error,
            String provider,
            boolean providerConfigured,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static AiJobDto from(AiRun run, boolean providerConfigured) {
            return new AiJobDto(
                    run.getId(), run.getStatus(), run.getProgress(), run.getMessage(),
                    run.getItineraryId(), run.getError(), run.getProvider(),
                    providerConfigured, run.getCreatedAt(), run.getUpdatedAt());
        }
    }
}
