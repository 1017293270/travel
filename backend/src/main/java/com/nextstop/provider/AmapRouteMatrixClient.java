package com.nextstop.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.nextstop.common.ApiException;
import io.github.resilience4j.bulkhead.annotation.Bulkhead;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Read-only AMap distance adapter.
 *
 * <p>The v3 distance endpoint accepts multiple origins and one destination per
 * request. Type {@code 1} is road-driving distance and duration. The API key is
 * never included in returned source URLs or log messages.</p>
 */
@Component
public class AmapRouteMatrixClient {
    static final String DEFAULT_BASE_URL = "https://restapi.amap.com";
    public static final String SOURCE_URL = DEFAULT_BASE_URL + "/v3/distance";
    private static final int MAX_ORIGINS = 100;

    private final String apiKey;
    private final RestClient client;

    @Autowired
    public AmapRouteMatrixClient(
            @Value("${providers.amap.api-key:${AMAP_API_KEY:}}") String apiKey,
            @Value("${providers.amap.base-url:https://restapi.amap.com}") String baseUrl,
            ProviderRestClientFactory clients
    ) {
        this.apiKey = normalizedKey(apiKey);
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(3));
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        this.client = clients.builder()
                .baseUrl(normalizedBaseUrl(baseUrl))
                .requestFactory(requestFactory)
                .build();
    }

    AmapRouteMatrixClient(String apiKey, RestClient client) {
        this.apiKey = normalizedKey(apiKey);
        this.client = client;
    }

    public boolean configured() {
        return !apiKey.isBlank();
    }

    @CircuitBreaker(name = "amap")
    @RateLimiter(name = "amap")
    @Bulkhead(name = "amap")
    public List<RouteLeg> drivingDistances(
            List<RoutePoint> origins,
            RoutePoint destination
    ) {
        requireConfigured();
        if (origins == null || origins.isEmpty()) {
            return List.of();
        }
        if (origins.size() > MAX_ORIGINS) {
            throw new IllegalArgumentException("AMap distance supports at most 100 origins");
        }
        requireCoordinates(destination);
        origins.forEach(AmapRouteMatrixClient::requireCoordinates);

        try {
            JsonNode payload = client.get()
                    .uri(
                            "/v3/distance?key={key}&origins={origins}"
                                    + "&destination={destination}&type=1",
                            apiKey,
                            coordinateList(origins),
                            coordinate(destination))
                    .retrieve()
                    .body(JsonNode.class);
            return parse(payload, origins, destination);
        } catch (RestClientResponseException exception) {
            throw providerFailure(exception.getStatusCode().value());
        } catch (ResourceAccessException exception) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "高德路线服务连接超时");
        }
    }

    static List<RouteLeg> parse(
            JsonNode payload,
            List<RoutePoint> origins,
            RoutePoint destination
    ) {
        verifySuccess(payload);
        List<RouteLeg> result = new ArrayList<>();
        JsonNode rawResults = payload.path("results");
        if (!rawResults.isArray()) {
            return List.of();
        }
        OffsetDateTime fetchedAt = OffsetDateTime.now(ZoneOffset.UTC);
        for (JsonNode raw : rawResults) {
            Integer originIndex = positiveInteger(raw.path("origin_id").asText());
            Long distanceMeters = nonNegativeLong(raw.path("distance").asText());
            Long durationSeconds = nonNegativeLong(raw.path("duration").asText());
            if (originIndex == null
                    || originIndex > origins.size()
                    || distanceMeters == null
                    || durationSeconds == null) {
                continue;
            }
            int durationMinutes = (int) Math.min(
                    Integer.MAX_VALUE,
                    Math.max(1L, (durationSeconds + 59L) / 60L));
            RoutePoint origin = origins.get(originIndex - 1);
            result.add(new RouteLeg(
                    origin.placeId(),
                    destination.placeId(),
                    distanceMeters,
                    durationMinutes,
                    fetchedAt));
        }
        return List.copyOf(result);
    }

    private void requireConfigured() {
        if (!configured()) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "高德路线服务未配置，请在服务端设置 AMAP_API_KEY"
            );
        }
    }

    private static void requireCoordinates(RoutePoint point) {
        if (point == null
                || point.placeId() == null
                || point.longitude() == null
                || point.latitude() == null) {
            throw new IllegalArgumentException("Route point requires an id and coordinates");
        }
    }

    private static String coordinateList(List<RoutePoint> points) {
        return points.stream()
                .map(AmapRouteMatrixClient::coordinate)
                .reduce((left, right) -> left + "|" + right)
                .orElse("");
    }

    private static String coordinate(RoutePoint point) {
        return point.longitude().setScale(6, RoundingMode.HALF_UP).toPlainString()
                + ","
                + point.latitude().setScale(6, RoundingMode.HALF_UP).toPlainString();
    }

    private static void verifySuccess(JsonNode payload) {
        if (payload == null) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "高德路线服务返回了空响应");
        }
        if (!"1".equals(payload.path("status").asText())) {
            String code = payload.path("infocode").asText("unknown");
            throw new ApiException(
                    HttpStatus.BAD_GATEWAY,
                    "高德路线服务请求失败（" + code + "）"
            );
        }
    }

    private static Integer positiveInteger(String raw) {
        try {
            int parsed = Integer.parseInt(raw);
            return parsed > 0 ? parsed : null;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static Long nonNegativeLong(String raw) {
        try {
            long parsed = Long.parseLong(raw);
            return parsed >= 0 ? parsed : null;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static ApiException providerFailure(int status) {
        if (status == 429) {
            return new ApiException(HttpStatus.TOO_MANY_REQUESTS, "高德路线服务请求过于频繁");
        }
        if (status == 401 || status == 403) {
            return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "高德路线服务凭据无效");
        }
        return new ApiException(HttpStatus.BAD_GATEWAY, "高德路线服务暂时不可用");
    }

    private static String normalizedKey(String value) {
        return value == null ? "" : value.trim();
    }

    private static String normalizedBaseUrl(String value) {
        if (value == null || value.isBlank()) {
            return DEFAULT_BASE_URL;
        }
        return value.trim().replaceAll("/+$", "");
    }

    public record RoutePoint(
            UUID placeId,
            BigDecimal longitude,
            BigDecimal latitude
    ) {}

    public record RouteLeg(
            UUID originPlaceId,
            UUID destinationPlaceId,
            long distanceMeters,
            int durationMinutes,
            OffsetDateTime fetchedAt
    ) {}
}
