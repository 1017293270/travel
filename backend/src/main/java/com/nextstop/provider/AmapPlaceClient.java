package com.nextstop.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.nextstop.catalog.PlaceCategory;
import com.nextstop.common.ApiException;
import io.github.resilience4j.bulkhead.annotation.Bulkhead;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Read-only adapter for AMap Web Service v5 POI search/detail.
 */
@Component
public class AmapPlaceClient {
    private static final String BASE_URL = "https://restapi.amap.com";

    private final String apiKey;
    private final RestClient client;

    public AmapPlaceClient(
            @Value("${providers.amap.api-key:${AMAP_API_KEY:}}") String apiKey,
            ProviderRestClientFactory clients
    ) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(3));
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        this.client = clients.builder()
                .baseUrl(BASE_URL)
                .requestFactory(requestFactory)
                .build();
    }

    public boolean configured() {
        return !apiKey.isBlank();
    }

    @CircuitBreaker(name = "amap")
    @RateLimiter(name = "amap")
    @Bulkhead(name = "amap")
    public PlacePage search(
            String cityAdcode,
            PlaceCategory category,
            int pageNumber,
            int pageSize
    ) {
        requireConfigured();
        int safePage = Math.max(1, pageNumber);
        int safeSize = Math.max(1, Math.min(25, pageSize));
        try {
            JsonNode payload = client.get()
                    .uri(builder -> builder
                            .path("/v5/place/text")
                            .queryParam("key", apiKey)
                            .queryParam("types", amapTypes(category))
                            .queryParam("region", cityAdcode)
                            .queryParam("city_limit", "true")
                            .queryParam("show_fields", "business,photos")
                            .queryParam("page_size", safeSize)
                            .queryParam("page_num", safePage)
                            .build())
                    .retrieve()
                    .body(JsonNode.class);
            return parsePage(payload, category, safePage, safeSize);
        } catch (RestClientResponseException exception) {
            throw providerFailure(exception.getStatusCode().value());
        } catch (ResourceAccessException exception) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "高德地点服务连接超时");
        }
    }

    @CircuitBreaker(name = "amap")
    @RateLimiter(name = "amap")
    @Bulkhead(name = "amap")
    public PlaceFact detail(String providerPlaceId, PlaceCategory fallbackCategory) {
        requireConfigured();
        if (providerPlaceId == null || providerPlaceId.isBlank()) {
            throw new IllegalArgumentException("AMap place id must not be blank");
        }
        try {
            JsonNode payload = client.get()
                    .uri(builder -> builder
                            .path("/v5/place/detail")
                            .queryParam("key", apiKey)
                            .queryParam("id", providerPlaceId)
                            .queryParam("show_fields", "business,photos")
                            .build())
                    .retrieve()
                    .body(JsonNode.class);
            verifySuccess(payload);
            JsonNode pois = payload.path("pois");
            if (!pois.isArray() || pois.isEmpty()) {
                throw new ApiException(HttpStatus.NOT_FOUND, "高德没有返回这个地点");
            }
            return parsePlace(pois.get(0), fallbackCategory);
        } catch (RestClientResponseException exception) {
            throw providerFailure(exception.getStatusCode().value());
        } catch (ResourceAccessException exception) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "高德地点服务连接超时");
        }
    }

    private static PlacePage parsePage(
            JsonNode payload,
            PlaceCategory fallbackCategory,
            int pageNumber,
            int pageSize
    ) {
        verifySuccess(payload);
        List<PlaceFact> places = new ArrayList<>();
        JsonNode rawPlaces = payload.path("pois");
        if (rawPlaces.isArray()) {
            rawPlaces.forEach(raw -> places.add(parsePlace(raw, fallbackCategory)));
        }
        int count = parseInt(payload.path("count").asText(), places.size());
        boolean hasMore = pageNumber * pageSize < count;
        return new PlacePage(List.copyOf(places), count, pageNumber, hasMore, Instant.now());
    }

    private static PlaceFact parsePlace(JsonNode raw, PlaceCategory fallbackCategory) {
        Coordinates coordinates = parseCoordinates(raw.path("location").asText());
        JsonNode business = raw.path("business");
        List<String> photoUrls = new ArrayList<>();
        JsonNode photos = raw.path("photos");
        if (photos.isArray()) {
            for (JsonNode photo : photos) {
                String url = photo.path("url").asText();
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    photoUrls.add(url);
                }
            }
        }
        String businessHours = firstNonBlank(
                business.path("opentime_week").asText(),
                business.path("opentime_today").asText()
        );
        return new PlaceFact(
                raw.path("id").asText(),
                raw.path("name").asText(),
                categoryFromType(raw.path("typecode").asText(), fallbackCategory),
                raw.path("address").asText(),
                coordinates.longitude(),
                coordinates.latitude(),
                decimalOrNull(business.path("rating").asText()),
                decimalOrNull(business.path("cost").asText()),
                businessHours,
                business.path("tag").asText(null),
                List.copyOf(photoUrls),
                raw.path("pname").asText(null),
                raw.path("cityname").asText(null),
                raw.path("adname").asText(null),
                raw.path("adcode").asText(null),
                Instant.now()
        );
    }

    private static void verifySuccess(JsonNode payload) {
        if (payload == null) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "高德地点服务返回了空响应");
        }
        if (!"1".equals(payload.path("status").asText())) {
            String code = payload.path("infocode").asText("unknown");
            throw new ApiException(HttpStatus.BAD_GATEWAY, "高德地点服务请求失败（" + code + "）");
        }
    }

    private void requireConfigured() {
        if (!configured()) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "高德 Web Service 未配置，请在服务端设置 AMAP_API_KEY"
            );
        }
    }

    private static ApiException providerFailure(int status) {
        if (status == 429) {
            return new ApiException(HttpStatus.TOO_MANY_REQUESTS, "高德地点服务请求过于频繁");
        }
        return new ApiException(HttpStatus.BAD_GATEWAY, "高德地点服务暂时不可用");
    }

    private static String amapTypes(PlaceCategory category) {
        if (category == null) {
            return "050000|110000|140000";
        }
        return switch (category) {
            case FOOD -> "050000";
            case ATTRACTION, PARK -> "110000";
            case MUSEUM -> "140100";
            case SHOPPING -> "060000";
            case EXPERIENCE -> "110000|140000|160000";
            case OTHER -> "050000|110000|140000";
        };
    }

    private static PlaceCategory categoryFromType(String typeCode, PlaceCategory fallback) {
        if (typeCode == null || typeCode.length() < 2) {
            return fallback == null ? PlaceCategory.OTHER : fallback;
        }
        String prefix = typeCode.substring(0, 2).toLowerCase(Locale.ROOT);
        return switch (prefix) {
            case "05" -> PlaceCategory.FOOD;
            case "06" -> PlaceCategory.SHOPPING;
            case "11" -> PlaceCategory.ATTRACTION;
            case "14" -> PlaceCategory.MUSEUM;
            case "16" -> PlaceCategory.EXPERIENCE;
            default -> fallback == null ? PlaceCategory.OTHER : fallback;
        };
    }

    private static Coordinates parseCoordinates(String raw) {
        if (raw == null || !raw.contains(",")) {
            return new Coordinates(null, null);
        }
        String[] values = raw.split(",", 2);
        return new Coordinates(decimalOrNull(values[0]), decimalOrNull(values[1]));
    }

    private static BigDecimal decimalOrNull(String raw) {
        if (raw == null || raw.isBlank() || "[]".equals(raw)) {
            return null;
        }
        try {
            return new BigDecimal(raw.trim());
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static int parseInt(String raw, int fallback) {
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank() && !"[]".equals(value)) {
                return value;
            }
        }
        return null;
    }

    private record Coordinates(BigDecimal longitude, BigDecimal latitude) {}

    public record PlacePage(
            List<PlaceFact> items,
            int total,
            int page,
            boolean hasMore,
            Instant fetchedAt
    ) {}

    public record PlaceFact(
            String providerPlaceId,
            String name,
            PlaceCategory category,
            String address,
            BigDecimal longitude,
            BigDecimal latitude,
            BigDecimal rating,
            BigDecimal estimatedCost,
            String businessHours,
            String tag,
            List<String> photoUrls,
            String provinceName,
            String cityName,
            String districtName,
            String adcode,
            Instant fetchedAt
    ) {}
}
