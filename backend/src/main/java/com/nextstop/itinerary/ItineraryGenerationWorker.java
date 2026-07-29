package com.nextstop.itinerary;

import com.nextstop.ai.AiJobEventHub;
import com.nextstop.ai.AiPlanner;
import com.nextstop.ai.AiRun;
import com.nextstop.ai.AiRunRepository;
import com.nextstop.ai.AiRunStatus;
import com.nextstop.catalog.City;
import com.nextstop.catalog.CityRepository;
import com.nextstop.catalog.ContentStatus;
import com.nextstop.catalog.Place;
import com.nextstop.catalog.PlaceRepository;
import com.nextstop.room.MemberPreference;
import com.nextstop.room.TripMember;
import com.nextstop.room.TripRoom;
import com.nextstop.readiness.TripReadiness;
import com.nextstop.provider.AmapRouteMatrixClient;
import com.nextstop.provider.QWeatherClient;
import com.nextstop.provider.RouteMatrixService;
import com.nextstop.provider.WeatherService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.time.LocalDate;
import java.time.ZoneId;

@Component
public class ItineraryGenerationWorker {
    private final AiRunRepository runs;
    private final CityRepository cities;
    private final PlaceRepository places;
    private final ItineraryRepository itineraries;
    private final ItineraryValidationService validator;
    private final ObjectProvider<AiPlanner> planners;
    private final TransactionTemplate transactions;
    private final AiJobEventHub events;
    private final WeatherService weather;
    private final RouteMatrixService routes;
    private final TripReadiness readiness;

    public ItineraryGenerationWorker(
            AiRunRepository runs,
            CityRepository cities,
            PlaceRepository places,
            ItineraryRepository itineraries,
            ItineraryValidationService validator,
            ObjectProvider<AiPlanner> planners,
            TransactionTemplate transactions,
            AiJobEventHub events,
            WeatherService weather,
            RouteMatrixService routes,
            TripReadiness readiness
    ) {
        this.runs = runs;
        this.cities = cities;
        this.places = places;
        this.itineraries = itineraries;
        this.validator = validator;
        this.planners = planners;
        this.transactions = transactions;
        this.events = events;
        this.weather = weather;
        this.routes = routes;
        this.readiness = readiness;
    }

    @Async
    public void generate(
            UUID jobId,
            UUID cityId,
            UUID baseItineraryId,
            String instruction
    ) {
        AiPlanner planner = planners.orderedStream()
                .filter(AiPlanner::configured)
                .findFirst()
                .orElse(null);
        if (planner == null) {
            fail(jobId, "AI 数据源未配置，请先配置 MiniMax API Key");
            return;
        }
        try {
            PlanningSnapshot snapshot = transactions.execute(status ->
                    loadContext(jobId, cityId, baseItineraryId, instruction, planner));
            if (snapshot == null) {
                throw new IllegalStateException("无法读取行程生成上下文");
            }
            // All provider I/O intentionally happens after the read
            // transaction has completed.
            AiPlanner.PlanContext context = withProviderFacts(snapshot);
            publish(jobId);
            AiPlanner.PlanDraft draft = planner.generate(context);
            transactions.executeWithoutResult(status -> persist(
                    jobId,
                    cityId,
                    draft,
                    context.planningInputVersion(),
                    context.planningFactsHash()));
            publish(jobId);
        } catch (Exception exception) {
            fail(jobId, safeMessage(exception));
        }
    }

    private PlanningSnapshot loadContext(
            UUID jobId,
            UUID cityId,
            UUID baseItineraryId,
            String instruction,
            AiPlanner planner
    ) {
        AiRun run = run(jobId);
        if (run.getStatus() == AiRunStatus.CANCELLED) {
            throw new IllegalStateException("任务已取消");
        }
        City city = cities.findById(cityId)
                .orElseThrow(() -> new IllegalStateException("目标城市不存在"));
        TripRoom room = run.getRoom();
        run.running(planner);
        TripReadiness.ConfirmedPlanningFacts planningFacts =
                readiness.confirmedForPlanning(
                        new TripReadiness.PlanningRequest(room.getId(), cityId));
        List<AiPlanner.MemberContext> members = room.getMembers().stream()
                .map(member -> memberContext(
                        member,
                        planningFacts.memberConstraints().getOrDefault(
                                member.getId(), Map.of())))
                .toList();
        List<AiPlanner.PlaceFact> placeFacts = places
                .findTop100ByCityIdAndStatusNotOrderByRatingDesc(cityId, ContentStatus.DISABLED)
                .stream()
                .map(ItineraryGenerationWorker::placeFact)
                .toList();
        AiPlanner.BaseItineraryContext baseItinerary =
                baseItineraryId == null ? null : baseItinerary(room, city, baseItineraryId);
        AiPlanner.PlanContext context = new AiPlanner.PlanContext(
                room.getCode(), city.getId(), city.getName(),
                room.getStartDate(), room.getEndDate(), room.getBudget(),
                members,
                placeFacts,
                planningFacts.anchors().stream()
                        .map(ItineraryGenerationWorker::anchorContext)
                        .toList(),
                planningFacts.planningInputVersion(),
                planningFacts.factsHash(),
                null,
                null,
                instruction,
                baseItinerary);
        WeatherInput weatherInput = new WeatherInput(
                city.getAdcode(), city.getLongitude(), city.getLatitude(),
                room.getStartDate(), room.getEndDate());
        return new PlanningSnapshot(context, weatherInput);
    }

    private void persist(
            UUID jobId,
            UUID cityId,
            AiPlanner.PlanDraft draft,
            long planningInputVersion,
            String planningFactsHash
    ) {
        AiRun run = run(jobId);
        if (run.getStatus() != AiRunStatus.RUNNING) return;
        run.progress(80, "正在校验时间、预算和景点");
        TripRoom room = run.getRoom();
        City city = cities.findById(cityId)
                .orElseThrow(() -> new IllegalStateException("目标城市不存在"));
        List<UUID> placeIds = draft.days().stream()
                .flatMap(day -> day.items().stream())
                .map(AiPlanner.ItemDraft::placeId)
                .distinct()
                .toList();
        List<Place> loadedPlaces = places.findAllById(placeIds);
        Map<UUID, Place> placeMap = validator.validate(draft, room, city, loadedPlaces);
        ItineraryVersion itinerary = new ItineraryVersion(
                room, city, draft.summary(), draft.assumptions(), draft.risks(), "AI");
        itinerary.capturePlanningFacts(planningInputVersion, planningFactsHash);
        for (AiPlanner.DayDraft dayDraft : draft.days()) {
            ItineraryDay day = new ItineraryDay(
                    itinerary, dayDraft.dayNumber(), dayDraft.date(), dayDraft.theme(),
                    dayDraft.estimatedCost(), dayDraft.rainyDayAlternative());
            int order = 0;
            for (AiPlanner.ItemDraft item : dayDraft.items()) {
                List<String> citations = item.citations() == null ? List.of()
                        : item.citations().stream()
                                .map(AiPlanner.Citation::url)
                                .filter(java.util.Objects::nonNull)
                                .toList();
                day.addItem(new ItineraryItem(
                        day, placeMap.get(item.placeId()), item.startTime(), item.endTime(),
                        item.suggestedDurationMinutes(), item.transportMode(), item.travelMinutes(),
                        item.estimatedCost(), item.reason(), citations, item.risks(), order++));
            }
            itinerary.addDay(day);
        }
        ItineraryVersion saved = itineraries.save(itinerary);
        run.succeed(
                saved.getId(), draft.providerRequestId(),
                draft.inputTokens(), draft.outputTokens());
    }

    private void fail(UUID jobId, String message) {
        transactions.executeWithoutResult(status -> run(jobId).fail(message));
        publish(jobId);
    }

    private void publish(UUID jobId) {
        transactions.executeWithoutResult(status -> {
            AiRun run = run(jobId);
            events.publish(
                    jobId,
                    ItineraryDtos.AiJobDto.from(run, configured()),
                    run.getStatus().terminal());
        });
    }

    private AiRun run(UUID jobId) {
        return runs.findWithRoomAndMemberById(jobId)
                .orElseThrow(() -> new IllegalStateException("AI 任务不存在"));
    }

    private boolean configured() {
        return planners.orderedStream().anyMatch(AiPlanner::configured);
    }

    private static AiPlanner.MemberContext memberContext(
            TripMember member,
            Map<String, String> constraints
    ) {
        MemberPreference preference = member.getPreference();
        String pace = preference == null
                ? constraints.getOrDefault("walkingTolerance", "MODERATE")
                : preference.getPace().name();
        List<String> interests = preference == null
                ? List.of()
                : preference.getInterests();
        return new AiPlanner.MemberContext(
                member.getDepartureCity(),
                pace,
                interests,
                Map.copyOf(constraints));
    }

    private static AiPlanner.BookingAnchorContext anchorContext(
            TripReadiness.ConfirmedAnchor anchor
    ) {
        return new AiPlanner.BookingAnchorContext(
                anchor.id(),
                anchor.kind().name(),
                anchor.title(),
                anchor.startsAt(),
                anchor.endsAt(),
                anchor.location(),
                anchor.details());
    }

    private static AiPlanner.PlaceFact placeFact(Place place) {
        return new AiPlanner.PlaceFact(
                place.getId(), place.getName(), place.getCategory().name(),
                place.getAddress(), place.getBusinessHours(), place.getTicketPrice(),
                place.getSource(), place.getSourceUrl(),
                place.getLongitude(), place.getLatitude());
    }

    private AiPlanner.BaseItineraryContext baseItinerary(
            TripRoom room,
            City city,
            UUID baseItineraryId
    ) {
        ItineraryVersion itinerary = itineraries.findDetailedById(baseItineraryId)
                .orElseThrow(() -> new IllegalStateException("要调整的行程不存在"));
        if (!itinerary.getRoom().getId().equals(room.getId())) {
            throw new IllegalStateException("要调整的行程不属于当前房间");
        }
        if (!itinerary.getCity().getId().equals(city.getId())) {
            throw new IllegalStateException("要调整的行程与目标城市不一致");
        }
        List<AiPlanner.BaseDayContext> days = itinerary.getDays().stream()
                .map(day -> new AiPlanner.BaseDayContext(
                        day.getDayNumber(),
                        day.getDate(),
                        day.getTheme(),
                        day.getItems().stream()
                                .map(item -> new AiPlanner.BaseItemContext(
                                        item.getPlace().getId(),
                                        item.getStartTime(),
                                        item.getEndTime(),
                                        item.getTransportMode(),
                                        item.getTravelMinutes(),
                                        item.getEstimatedCost()))
                                .toList()))
                .toList();
        return new AiPlanner.BaseItineraryContext(
                itinerary.getId(), itinerary.getSummary(), days);
    }

    private AiPlanner.PlanContext withProviderFacts(PlanningSnapshot snapshot) {
        AiPlanner.PlanContext context = snapshot.context();
        return new AiPlanner.PlanContext(
                context.roomCode(), context.cityId(), context.cityName(),
                context.startDate(), context.endDate(), context.budget(),
                context.members(),
                context.places(),
                context.confirmedAnchors(),
                context.planningInputVersion(),
                context.planningFactsHash(),
                weatherContext(snapshot.weatherInput()),
                routeMatrixContext(context.places()),
                context.adjustmentInstruction(), context.baseItinerary());
    }

    private AiPlanner.RouteMatrixContext routeMatrixContext(
            List<AiPlanner.PlaceFact> placeFacts
    ) {
        try {
            RouteMatrixService.MatrixResult matrix = routes.matrix(placeFacts);
            List<AiPlanner.RouteLegContext> legs = matrix.legs().stream()
                    .map(leg -> new AiPlanner.RouteLegContext(
                            leg.originPlaceId(),
                            leg.destinationPlaceId(),
                            leg.distanceMeters(),
                            leg.durationMinutes()))
                    .toList();
            return new AiPlanner.RouteMatrixContext(
                    matrix.providerConfigured(),
                    matrix.status(),
                    matrix.mode(),
                    legs,
                    matrix.updatedAt(),
                    matrix.sourceUrl());
        } catch (RuntimeException unavailable) {
            return new AiPlanner.RouteMatrixContext(
                    routes.configured(),
                    "高德路线数据暂时不可用，交通时长将留空",
                    "自驾",
                    List.of(),
                    null,
                    AmapRouteMatrixClient.SOURCE_URL);
        }
    }

    private AiPlanner.WeatherContext weatherContext(WeatherInput input) {
        if (!weather.configured()) {
            return new AiPlanner.WeatherContext(
                    false, "和风天气未配置", null, List.of(), null, null);
        }
        if (input.longitude() == null || input.latitude() == null) {
            return new AiPlanner.WeatherContext(
                    true, "城市缺少经纬度，暂时无法查询天气", null, List.of(), null, null);
        }
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Shanghai"));
        if (input.startDate().isAfter(today.plusDays(6))) {
            return new AiPlanner.WeatherContext(
                    true, "出发日期超出供应商七日预报范围", null, List.of(), null, null);
        }
        try {
            QWeatherClient.Forecast forecast =
                    weather.forecast(input.cacheId(), input.longitude(), input.latitude());
            QWeatherClient.CurrentWeather current =
                    input.startDate().isAfter(today.plusDays(1))
                            ? null
                            : weather.current(input.cacheId(), input.longitude(), input.latitude());
            List<AiPlanner.ForecastDayContext> days = forecast.days().stream()
                    .filter(day -> inTripRange(day.date(), input))
                    .map(day -> new AiPlanner.ForecastDayContext(
                            day.date(), day.textDay(), day.textNight(),
                            day.minimumTemperature(), day.maximumTemperature(),
                            day.precipitation(), day.windDirection(), day.windScale()))
                    .toList();
            AiPlanner.CurrentWeatherContext currentContext = current == null
                    ? null
                    : new AiPlanner.CurrentWeatherContext(
                            current.text(), current.temperature(), current.feelsLike(),
                            current.humidity(), current.windDirection(), current.windScale(),
                            current.observedAt());
            return new AiPlanner.WeatherContext(
                    true,
                    days.isEmpty()
                            ? "旅行日期暂无可用预报"
                            : input.endDate().isAfter(today.plusDays(6))
                                    ? "仅含七日范围内的部分预报；后续日期暂不可预测"
                                    : "近实时预报，仅供行程草稿参考",
                    currentContext,
                    days,
                    forecast.updatedAt(),
                    forecast.sourceUrl());
        } catch (RuntimeException unavailable) {
            return new AiPlanner.WeatherContext(
                    true, "天气数据暂时不可用", null, List.of(), null, null);
        }
    }

    private static boolean inTripRange(String rawDate, WeatherInput input) {
        try {
            LocalDate date = LocalDate.parse(rawDate);
            return !date.isBefore(input.startDate()) && !date.isAfter(input.endDate());
        } catch (RuntimeException invalidDate) {
            return false;
        }
    }

    private record PlanningSnapshot(
            AiPlanner.PlanContext context,
            WeatherInput weatherInput
    ) {}

    private record WeatherInput(
            String cacheId,
            BigDecimal longitude,
            BigDecimal latitude,
            LocalDate startDate,
            LocalDate endDate
    ) {}

    private static String safeMessage(Exception exception) {
        String message = exception.getMessage();
        if (message == null || message.isBlank()) return "AI 生成失败";
        message = message.replaceAll("(?i)bearer\\s+\\S+", "Bearer ***");
        return message.length() > 1000 ? message.substring(0, 1000) : message;
    }
}
