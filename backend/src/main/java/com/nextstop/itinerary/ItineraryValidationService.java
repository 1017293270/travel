package com.nextstop.itinerary;

import com.nextstop.ai.AiPlanner;
import com.nextstop.catalog.City;
import com.nextstop.catalog.Place;
import com.nextstop.common.ApiException;
import com.nextstop.room.Pace;
import com.nextstop.room.TripRoom;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class ItineraryValidationService {
    public Map<UUID, Place> validate(
            AiPlanner.PlanDraft draft,
            TripRoom room,
            City city,
            List<Place> loadedPlaces
    ) {
        if (draft == null || draft.days() == null || draft.days().isEmpty()) {
            throw invalid("AI 没有返回可用的每日安排");
        }
        Map<UUID, Place> places = loadedPlaces.stream()
                .collect(Collectors.toMap(Place::getId, Function.identity()));
        Set<Integer> dayNumbers = new HashSet<>();
        BigDecimal totalCost = BigDecimal.ZERO;
        int maximumMinutes = maxDailyMinutes(room);

        for (AiPlanner.DayDraft day : draft.days()) {
            if (!dayNumbers.add(day.dayNumber())) {
                throw invalid("行程中出现重复的天数");
            }
            if (day.date() == null
                    || day.date().isBefore(room.getStartDate())
                    || day.date().isAfter(room.getEndDate())) {
                throw invalid("行程日期超出旅行日期范围");
            }
            List<AiPlanner.ItemDraft> items = day.items() == null ? List.of() : day.items();
            List<AiPlanner.ItemDraft> sorted = items.stream()
                    .sorted(Comparator.comparing(AiPlanner.ItemDraft::startTime,
                            Comparator.nullsLast(Comparator.naturalOrder())))
                    .toList();
            LocalTime previousEnd = null;
            int activeMinutes = 0;
            for (AiPlanner.ItemDraft item : sorted) {
                Place place = places.get(item.placeId());
                if (place == null || !place.getCity().getId().equals(city.getId())) {
                    throw invalid("AI 使用了不存在或不属于目标城市的景点");
                }
                if (item.startTime() == null || item.endTime() == null
                        || !item.endTime().isAfter(item.startTime())) {
                    throw invalid("行程项目的开始或结束时间无效");
                }
                if (previousEnd != null && item.startTime().isBefore(previousEnd)) {
                    throw invalid("同一天的行程时间发生重叠");
                }
                if (item.travelMinutes() != null && item.travelMinutes() < 0) {
                    throw invalid("交通时间不能为负数");
                }
                int duration = Math.toIntExact(
                        Duration.between(item.startTime(), item.endTime()).toMinutes());
                activeMinutes += duration;
                previousEnd = item.endTime();
                if (item.estimatedCost() != null) {
                    if (item.estimatedCost().signum() < 0) throw invalid("费用不能为负数");
                    totalCost = totalCost.add(item.estimatedCost());
                }
            }
            if (activeMinutes > maximumMinutes) {
                throw invalid("每日活动时长不符合双方选择的旅行节奏");
            }
        }
        BigDecimal allowedBudget = BigDecimal.valueOf(room.getBudget()).multiply(new BigDecimal("1.20"));
        if (totalCost.compareTo(allowedBudget) > 0) {
            throw invalid("行程费用无合理说明地超过预算");
        }
        return places;
    }

    private static int maxDailyMinutes(TripRoom room) {
        boolean slow = room.getMembers().stream()
                .map(member -> member.getPreference())
                .filter(java.util.Objects::nonNull)
                .anyMatch(preference -> preference.getPace() == Pace.SLOW);
        if (slow) return 8 * 60;
        boolean full = room.getMembers().stream()
                .map(member -> member.getPreference())
                .filter(java.util.Objects::nonNull)
                .allMatch(preference -> preference.getPace() == Pace.FULL);
        return full ? 12 * 60 : 10 * 60;
    }

    private static ApiException invalid(String message) {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, message);
    }
}
