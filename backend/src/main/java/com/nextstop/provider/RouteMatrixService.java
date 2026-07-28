package com.nextstop.provider;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nextstop.ai.AiPlanner;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds a bounded directional route matrix with a six-hour read-through
 * Redis cache. Redis and provider failures degrade to a partial/empty matrix.
 */
@Service
public class RouteMatrixService {
    static final int MAX_CANDIDATES = 15;
    static final Duration CACHE_TTL = Duration.ofHours(6);

    private final AmapRouteMatrixClient client;
    private final ObjectProvider<StringRedisTemplate> redisProvider;
    private final ObjectMapper mapper;

    public RouteMatrixService(
            AmapRouteMatrixClient client,
            ObjectProvider<StringRedisTemplate> redisProvider,
            ObjectMapper mapper
    ) {
        this.client = client;
        this.redisProvider = redisProvider;
        this.mapper = mapper;
    }

    public boolean configured() {
        return client.configured();
    }

    public MatrixResult matrix(List<AiPlanner.PlaceFact> placeFacts) {
        if (!configured()) {
            return new MatrixResult(
                    false,
                    "高德路线服务未配置",
                    "自驾",
                    List.of(),
                    null,
                    AmapRouteMatrixClient.SOURCE_URL);
        }

        List<AmapRouteMatrixClient.RoutePoint> points = safePlaces(placeFacts).stream()
                .filter(place -> place.longitude() != null && place.latitude() != null)
                .limit(MAX_CANDIDATES)
                .map(place -> new AmapRouteMatrixClient.RoutePoint(
                        place.id(), place.longitude(), place.latitude()))
                .toList();
        if (points.size() < 2) {
            return new MatrixResult(
                    true,
                    "可用经纬度不足，无法计算地点间路线",
                    "自驾",
                    List.of(),
                    null,
                    AmapRouteMatrixClient.SOURCE_URL);
        }

        CacheAccess cache = new CacheAccess(redisProvider.getIfAvailable());
        List<AmapRouteMatrixClient.RouteLeg> legs = new ArrayList<>();
        boolean providerFailed = false;
        boolean incomplete = false;

        for (AmapRouteMatrixClient.RoutePoint destination : points) {
            List<AmapRouteMatrixClient.RoutePoint> missingOrigins = new ArrayList<>();
            for (AmapRouteMatrixClient.RoutePoint origin : points) {
                if (origin.placeId().equals(destination.placeId())) {
                    continue;
                }
                CachedLeg cached = cache.read(cacheKey(origin, destination));
                if (cached == null) {
                    missingOrigins.add(origin);
                } else {
                    legs.add(toLeg(origin, destination, cached));
                }
            }

            if (missingOrigins.isEmpty()) {
                continue;
            }
            if (providerFailed) {
                incomplete = true;
                continue;
            }
            try {
                List<AmapRouteMatrixClient.RouteLeg> loaded =
                        client.drivingDistances(missingOrigins, destination);
                Map<java.util.UUID, AmapRouteMatrixClient.RouteLeg> byOrigin =
                        new HashMap<>();
                for (AmapRouteMatrixClient.RouteLeg leg : loaded) {
                    byOrigin.put(leg.originPlaceId(), leg);
                    legs.add(leg);
                    AmapRouteMatrixClient.RoutePoint origin =
                            originById(missingOrigins, leg.originPlaceId());
                    if (origin != null) {
                        cache.write(
                                cacheKey(origin, destination),
                                new CachedLeg(
                                        leg.distanceMeters(),
                                        leg.durationMinutes(),
                                        leg.fetchedAt()));
                    }
                }
                if (byOrigin.size() != missingOrigins.size()) {
                    incomplete = true;
                }
            } catch (RuntimeException unavailable) {
                providerFailed = true;
                incomplete = true;
            }
        }

        int expected = points.size() * (points.size() - 1);
        if (legs.size() < expected) {
            incomplete = true;
        }
        OffsetDateTime updatedAt = legs.stream()
                .map(AmapRouteMatrixClient.RouteLeg::fetchedAt)
                .filter(java.util.Objects::nonNull)
                .max(OffsetDateTime::compareTo)
                .orElse(null);
        String status;
        if (legs.isEmpty() && providerFailed) {
            status = "高德路线服务暂时不可用，交通时长将留空";
        } else if (incomplete) {
            status = providerFailed
                    ? "高德路线服务暂时不可用，仅使用已缓存的部分路线"
                    : "部分地点缺少可用路线，相关交通时长将留空";
        } else {
            status = "已获取高德自驾路线矩阵";
        }
        return new MatrixResult(
                true,
                status,
                "自驾",
                List.copyOf(deduplicate(legs)),
                updatedAt,
                AmapRouteMatrixClient.SOURCE_URL);
    }

    private static AmapRouteMatrixClient.RoutePoint originById(
            List<AmapRouteMatrixClient.RoutePoint> points,
            java.util.UUID id
    ) {
        return points.stream()
                .filter(point -> point.placeId().equals(id))
                .findFirst()
                .orElse(null);
    }

    private static AmapRouteMatrixClient.RouteLeg toLeg(
            AmapRouteMatrixClient.RoutePoint origin,
            AmapRouteMatrixClient.RoutePoint destination,
            CachedLeg cached
    ) {
        return new AmapRouteMatrixClient.RouteLeg(
                origin.placeId(),
                destination.placeId(),
                cached.distanceMeters(),
                cached.durationMinutes(),
                cached.fetchedAt());
    }

    private static List<AmapRouteMatrixClient.RouteLeg> deduplicate(
            List<AmapRouteMatrixClient.RouteLeg> legs
    ) {
        Map<String, AmapRouteMatrixClient.RouteLeg> unique = new LinkedHashMap<>();
        for (AmapRouteMatrixClient.RouteLeg leg : legs) {
            unique.put(leg.originPlaceId() + ":" + leg.destinationPlaceId(), leg);
        }
        return new ArrayList<>(unique.values());
    }

    private static String cacheKey(
            AmapRouteMatrixClient.RoutePoint origin,
            AmapRouteMatrixClient.RoutePoint destination
    ) {
        return "nextstop:route:drive:"
                + coordinate(origin.longitude()) + "," + coordinate(origin.latitude())
                + ":"
                + coordinate(destination.longitude()) + "," + coordinate(destination.latitude());
    }

    private static String coordinate(BigDecimal value) {
        return value.setScale(6, RoundingMode.HALF_UP).toPlainString();
    }

    private static List<AiPlanner.PlaceFact> safePlaces(
            List<AiPlanner.PlaceFact> places
    ) {
        return places == null ? List.of() : places;
    }

    private record CachedLeg(
            long distanceMeters,
            int durationMinutes,
            OffsetDateTime fetchedAt
    ) {
        private CachedLeg {
            if (fetchedAt == null) {
                fetchedAt = OffsetDateTime.now(ZoneOffset.UTC);
            }
        }
    }

    private final class CacheAccess {
        private final StringRedisTemplate redis;
        private boolean active;

        private CacheAccess(StringRedisTemplate redis) {
            this.redis = redis;
            this.active = redis != null;
        }

        private CachedLeg read(String key) {
            if (!active) {
                return null;
            }
            try {
                String value = redis.opsForValue().get(key);
                return value == null || value.isBlank()
                        ? null
                        : mapper.readValue(value, CachedLeg.class);
            } catch (RuntimeException | JsonProcessingException ignored) {
                active = false;
                return null;
            }
        }

        private void write(String key, CachedLeg value) {
            if (!active) {
                return;
            }
            try {
                redis.opsForValue().set(
                        key,
                        mapper.writeValueAsString(value),
                        CACHE_TTL);
            } catch (RuntimeException | JsonProcessingException ignored) {
                // Disable Redis for the rest of this matrix computation. This
                // avoids multiplying a Redis timeout by every route pair.
                active = false;
            }
        }
    }

    public record MatrixResult(
            boolean providerConfigured,
            String status,
            String mode,
            List<AmapRouteMatrixClient.RouteLeg> legs,
            OffsetDateTime updatedAt,
            String sourceUrl
    ) {}
}
