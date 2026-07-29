package com.nextstop.ai;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nextstop.common.ApiException;
import com.nextstop.common.Hashing;
import com.nextstop.config.AiProperties;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * MiniMax implementation of the supplier-neutral planning boundary.
 *
 * <p>MiniMax may propose prose and ordering, but this class re-validates all IDs, dates, time
 * ranges, costs and citations before the domain service can persist a draft.</p>
 */
@Component
public class MiniMaxAiPlanner implements AiPlanner {
    private static final String SYSTEM_INSTRUCTIONS = """
            你是双人旅行行程规划器。只输出一个合法 JSON 对象，不要 Markdown、代码围栏或解释文字。
            只能使用输入 places 中真实存在的 placeId，绝不创造地点、营业时间、票价或交通时长。
            weather 仅是带更新时间的供应商预报；为空、不可用或超出预报范围时，不得编造天气。
            businessHours 为空时必须在对应项目 risks 中注明“营业时间待核验”。
            routeMatrix 是唯一允许使用的交通时长证据。只有连续两个地点存在完全匹配的有向 leg 时，
            后一个地点的 travelMinutes 才能使用该 leg.durationMinutes；否则必须为 null，不能估算、换算或猜测。
            每天第一个地点没有住宿/出发点坐标，因此 travelMinutes 必须为 null。
            日期必须在旅行起止日期内；同一天项目不得重叠；费用使用人民币且不得无理由超出人均预算。
            citations 只能复制 places.sourceUrl 中已有 URL；没有 URL 时返回空数组。
            输出字段固定为：
            {
              "summary": "string",
              "assumptions": ["string"],
              "risks": ["string"],
              "days": [{
                "dayNumber": 1,
                "date": "YYYY-MM-DD",
                "theme": "string",
                "estimatedCost": 0,
                "rainyDayAlternative": "string or null",
                "items": [{
                  "placeId": "uuid",
                  "startTime": "HH:mm",
                  "endTime": "HH:mm",
                  "suggestedDurationMinutes": 90,
                  "transportMode": "步行/公共交通/出租车/网约车/自驾/无",
                  "travelMinutes": null,
                  "estimatedCost": 0,
                  "reason": "string",
                  "citations": [{"title":"string","url":"https://..."}],
                  "risks": ["string"]
                }]
              }]
            }
            """;

    private final MiniMaxResponsesClient client;
    private final AiProperties properties;
    private final ObjectMapper mapper;

    public MiniMaxAiPlanner(
            MiniMaxResponsesClient client,
            AiProperties properties,
            ObjectMapper mapper
    ) {
        this.client = client;
        this.properties = properties;
        this.mapper = mapper;
    }

    @Override
    public String provider() {
        return "minimax";
    }

    @Override
    public String model() {
        return properties.model();
    }

    @Override
    public boolean configured() {
        return client.configured();
    }

    @Override
    public PlanDraft generate(PlanContext context) {
        validateContext(context);
        String input;
        try {
            input = mapper.writeValueAsString(buildInput(context));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize itinerary context", exception);
        }

        String roomHash = Hashing.sha256(context.roomCode()).substring(0, 16);
        MiniMaxResponsesClient.Completion completion = client.generate(
                SYSTEM_INSTRUCTIONS,
                input,
                Map.of("task", "itinerary", "room_hash", roomHash)
        );
        GeneratedPlan generated = parse(completion.text());
        return validateAndMap(context, generated, completion);
    }

    private Map<String, Object> buildInput(PlanContext context) {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("cityId", context.cityId());
        input.put("cityName", context.cityName());
        input.put("startDate", context.startDate());
        input.put("endDate", context.endDate());
        input.put("perPersonBudgetCny", context.budget());
        input.put("members", context.members());
        input.put("places", context.places());
        input.put("confirmedBookingAnchors", context.confirmedAnchors());
        input.put("planningInputVersion", context.planningInputVersion());
        input.put("weather", context.weather());
        input.put("routeMatrix", context.routeMatrix());
        if (context.adjustmentInstruction() != null
                && !context.adjustmentInstruction().isBlank()) {
            input.put("adjustmentInstruction", context.adjustmentInstruction());
            input.put("baseItinerary", context.baseItinerary());
        }
        boolean hasRouteEvidence = context.routeMatrix() != null
                && context.routeMatrix().legs() != null
                && !context.routeMatrix().legs().isEmpty();
        input.put("explicitConstraint", hasRouteEvidence
                ? "交通时长只能逐字采用 routeMatrix 中对应 originPlaceId→destinationPlaceId 的 durationMinutes；"
                        + "后端会覆盖模型返回值。不存在对应有向 leg 时必须返回 null。"
                : "没有可用路线矩阵证据，因此所有 travelMinutes 必须为 null，并提示交通时间待核验。");
        return input;
    }

    private GeneratedPlan parse(String rawText) {
        String json = extractJson(rawText);
        try {
            return mapper.readValue(json, GeneratedPlan.class);
        } catch (JsonProcessingException exception) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "MiniMax 返回的行程结构无法解析");
        }
    }

    private PlanDraft validateAndMap(
            PlanContext context,
            GeneratedPlan generated,
            MiniMaxResponsesClient.Completion completion
    ) {
        if (generated == null || generated.days() == null || generated.days().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "MiniMax 没有生成任何行程日期");
        }
        long tripDays = ChronoUnit.DAYS.between(context.startDate(), context.endDate()) + 1;
        if (generated.days().size() > tripDays) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "MiniMax 生成的天数超过旅行日期范围");
        }

        Map<UUID, PlaceFact> allowedPlaces = new HashMap<>();
        for (PlaceFact place : context.places()) {
            allowedPlaces.put(place.id(), place);
        }
        Map<RouteKey, RouteLegContext> routeLegs = routeLegs(context.routeMatrix());
        Set<Integer> dayNumbers = new HashSet<>();
        Set<LocalDate> dates = new HashSet<>();
        List<DayDraft> days = new ArrayList<>();
        BigDecimal totalCost = BigDecimal.ZERO;

        for (GeneratedDay rawDay : generated.days().stream()
                .sorted(Comparator.comparingInt(GeneratedDay::dayNumber))
                .toList()) {
            if (rawDay.dayNumber() < 1 || !dayNumbers.add(rawDay.dayNumber())) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "MiniMax 生成了无效或重复的日期序号");
            }
            if (rawDay.date() == null
                    || rawDay.date().isBefore(context.startDate())
                    || rawDay.date().isAfter(context.endDate())
                    || !dates.add(rawDay.date())) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "MiniMax 生成了范围外或重复的日期");
            }

            List<ItemDraft> items =
                    validateItems(context, rawDay, allowedPlaces, routeLegs);
            BigDecimal itemCost = items.stream()
                    .map(ItemDraft::estimatedCost)
                    .filter(java.util.Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal dayCost = nonNegative(rawDay.estimatedCost());
            if (dayCost == null || dayCost.compareTo(itemCost) < 0) {
                dayCost = itemCost;
            }
            totalCost = totalCost.add(dayCost);
            days.add(new DayDraft(
                    rawDay.dayNumber(),
                    rawDay.date(),
                    safeText(rawDay.theme(), "自由探索"),
                    dayCost.setScale(2, RoundingMode.HALF_UP),
                    blankToNull(rawDay.rainyDayAlternative()),
                    List.copyOf(items)
            ));
        }

        if (context.budget() > 0
                && totalCost.compareTo(BigDecimal.valueOf(context.budget()).multiply(new BigDecimal("1.20"))) > 0) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "MiniMax 生成的预估费用明显超过人均预算");
        }

        List<String> planRisks = new ArrayList<>(safeList(generated.risks()));
        if (context.routeMatrix() == null) {
            planRisks.add("路线矩阵不可用，未提供交通时长");
        } else if (context.routeMatrix().status() != null
                && !context.routeMatrix().status().startsWith("已获取")) {
            planRisks.add(context.routeMatrix().status());
        }

        return new PlanDraft(
                safeText(generated.summary(), context.cityName() + "双人旅行草稿"),
                safeList(generated.assumptions()),
                planRisks.stream()
                        .filter(java.util.Objects::nonNull)
                        .map(String::trim)
                        .filter(value -> !value.isBlank())
                        .distinct()
                        .toList(),
                List.copyOf(days),
                completion.requestId(),
                completion.inputTokens(),
                completion.outputTokens()
        );
    }

    private List<ItemDraft> validateItems(
            PlanContext context,
            GeneratedDay rawDay,
            Map<UUID, PlaceFact> allowedPlaces,
            Map<RouteKey, RouteLegContext> routeLegs
    ) {
        if (rawDay.items() == null || rawDay.items().isEmpty()) {
            return List.of();
        }
        List<GeneratedItem> sorted = rawDay.items().stream()
                .sorted(Comparator.comparing(GeneratedItem::startTime,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        List<ItemDraft> result = new ArrayList<>();
        LocalTime previousEnd = null;
        UUID previousPlaceId = null;
        int activityMinutes = 0;

        for (GeneratedItem item : sorted) {
            PlaceFact fact = allowedPlaces.get(item.placeId());
            if (fact == null) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "MiniMax 使用了数据库中不存在的景点");
            }
            if (item.startTime() == null
                    || item.endTime() == null
                    || !item.endTime().isAfter(item.startTime())) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "MiniMax 生成了无效的活动时间");
            }
            if (previousEnd != null && item.startTime().isBefore(previousEnd)) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "MiniMax 生成的同日活动时间发生重叠");
            }
            int duration = (int) Duration.between(item.startTime(), item.endTime()).toMinutes();
            activityMinutes += duration;

            List<String> risks = new ArrayList<>(safeList(item.risks()));
            if (fact.businessHours() == null || fact.businessHours().isBlank()) {
                risks.add("营业时间待核验");
            }

            RouteLegContext routeLeg = previousPlaceId == null
                    ? null
                    : routeLegs.get(new RouteKey(previousPlaceId, fact.id()));
            Integer travelMinutes = null;
            String transportMode = "待规划";
            if (previousPlaceId == null) {
                risks.add("当日首站从住宿或出发点的交通时间待确定");
            } else if (routeLeg == null) {
                risks.add("该段缺少路线矩阵证据，交通时间已留空");
            } else {
                travelMinutes = routeLeg.durationMinutes();
                transportMode = "自驾";
                long availableMinutes =
                        Duration.between(previousEnd, item.startTime()).toMinutes();
                if (availableMinutes < travelMinutes) {
                    throw new ApiException(
                            HttpStatus.BAD_GATEWAY,
                            "MiniMax 安排的地点间隔不足以完成真实路线交通"
                    );
                }
            }

            List<Citation> citations = new ArrayList<>();
            if (isHttpUrl(fact.sourceUrl())) {
                citations.add(new Citation(
                        fact.source() == null || fact.source().isBlank()
                                ? fact.name() + "来源" : fact.source(),
                        fact.sourceUrl()
                ));
            }
            result.add(new ItemDraft(
                    fact.id(),
                    item.startTime(),
                    item.endTime(),
                    duration,
                    transportMode,
                    travelMinutes,
                    nonNegative(item.estimatedCost()),
                    safeText(item.reason(), "符合双方偏好"),
                    List.copyOf(citations),
                    risks.stream().filter(java.util.Objects::nonNull).distinct().toList()
            ));
            previousEnd = item.endTime();
            previousPlaceId = fact.id();
        }

        int maximumMinutes = paceLimit(context.members());
        if (activityMinutes > maximumMinutes) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "MiniMax 生成的每日活动强度超过双方节奏");
        }
        return result;
    }

    private static Map<RouteKey, RouteLegContext> routeLegs(
            RouteMatrixContext matrix
    ) {
        if (matrix == null || matrix.legs() == null) {
            return Map.of();
        }
        Map<RouteKey, RouteLegContext> result = new HashMap<>();
        for (RouteLegContext leg : matrix.legs()) {
            if (leg == null
                    || leg.originPlaceId() == null
                    || leg.destinationPlaceId() == null
                    || leg.durationMinutes() <= 0) {
                continue;
            }
            result.put(
                    new RouteKey(leg.originPlaceId(), leg.destinationPlaceId()),
                    leg);
        }
        return Map.copyOf(result);
    }

    private static void validateContext(PlanContext context) {
        if (context == null
                || context.roomCode() == null
                || context.cityId() == null
                || context.startDate() == null
                || context.endDate() == null) {
            throw new IllegalArgumentException("Incomplete itinerary context");
        }
        if (context.endDate().isBefore(context.startDate())) {
            throw new IllegalArgumentException("Trip end date is before start date");
        }
        if (context.places() == null || context.places().isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "这座城市还没有可用于生成行程的已收录景点");
        }
    }

    private static int paceLimit(List<MemberContext> members) {
        int result = 720;
        if (members == null || members.isEmpty()) {
            return 540;
        }
        for (MemberContext member : members) {
            String pace = member.pace() == null ? "balanced" : member.pace().toLowerCase();
            int memberLimit = switch (pace) {
                case "slow", "light" -> 360;
                case "full", "long" -> 720;
                default -> 540;
            };
            result = Math.min(result, memberLimit);
        }
        return result;
    }

    private static String extractJson(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "MiniMax 返回了空行程");
        }
        int first = raw.indexOf('{');
        int last = raw.lastIndexOf('}');
        if (first < 0 || last <= first) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "MiniMax 没有返回 JSON 行程");
        }
        return raw.substring(first, last + 1);
    }

    private static BigDecimal nonNegative(BigDecimal value) {
        if (value == null) {
            return null;
        }
        return value.signum() < 0 ? BigDecimal.ZERO : value;
    }

    private static boolean isHttpUrl(String value) {
        return value != null && (value.startsWith("https://") || value.startsWith("http://"));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String safeText(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static List<String> safeList(List<String> values) {
        return values == null
                ? List.of()
                : values.stream()
                        .filter(value -> value != null && !value.isBlank())
                        .map(String::trim)
                        .distinct()
                        .toList();
    }

    private record GeneratedPlan(
            String summary,
            List<String> assumptions,
            List<String> risks,
            List<GeneratedDay> days
    ) {}

    private record GeneratedDay(
            int dayNumber,
            LocalDate date,
            String theme,
            BigDecimal estimatedCost,
            String rainyDayAlternative,
            List<GeneratedItem> items
    ) {}

    private record GeneratedItem(
            UUID placeId,
            LocalTime startTime,
            LocalTime endTime,
            Integer suggestedDurationMinutes,
            String transportMode,
            Integer travelMinutes,
            BigDecimal estimatedCost,
            String reason,
            List<GeneratedCitation> citations,
            List<String> risks
    ) {}

    private record GeneratedCitation(String title, String url) {}

    private record RouteKey(UUID originPlaceId, UUID destinationPlaceId) {}
}
