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
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Read-only adapter for AMap's v3 administrative district endpoint.
 */
@Component
public class AmapDistrictClient {
    private static final String BASE_URL = "https://restapi.amap.com";

    private final String apiKey;
    private final RestClient client;

    @Autowired
    public AmapDistrictClient(
            @Value("${providers.amap.api-key:${AMAP_API_KEY:}}") String apiKey,
            ProviderRestClientFactory clients
    ) {
        this(apiKey, configuredBuilder(clients));
    }

    AmapDistrictClient(String apiKey, RestClient.Builder builder) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.client = builder.baseUrl(BASE_URL).build();
    }

    private static RestClient.Builder configuredBuilder(ProviderRestClientFactory clients) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(3));
        requestFactory.setReadTimeout(Duration.ofSeconds(8));
        return clients.builder().requestFactory(requestFactory);
    }

    public boolean configured() {
        return !apiKey.isBlank();
    }

    @CircuitBreaker(name = "amap")
    @RateLimiter(name = "amap")
    @Bulkhead(name = "amap")
    public NationalCatalog fetchNationalCatalog() {
        requireConfigured();
        try {
            JsonNode payload = client.get()
                    .uri(builder -> builder
                            .path("/v3/config/district")
                            .queryParam("key", apiKey)
                            .queryParam("keywords", "中国")
                            .queryParam("subdistrict", 2)
                            .queryParam("extensions", "base")
                            .queryParam("output", "JSON")
                            .build())
                    .retrieve()
                    .body(JsonNode.class);
            return parse(payload);
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().value() == 429) {
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "高德行政区划服务请求过于频繁");
            }
            throw new ApiException(HttpStatus.BAD_GATEWAY, "高德行政区划服务暂时不可用");
        } catch (ResourceAccessException exception) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "高德行政区划服务连接超时");
        }
    }

    static NationalCatalog parse(JsonNode payload) {
        verifySuccess(payload);
        JsonNode countries = payload.path("districts");
        if (!countries.isArray() || countries.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "高德行政区划服务未返回中国目录");
        }

        Map<String, ProvinceFact> provinces = new LinkedHashMap<>();
        for (JsonNode country : countries) {
            JsonNode rawProvinces = country.path("districts");
            if (!rawProvinces.isArray()) continue;
            for (JsonNode rawProvince : rawProvinces) {
                ProvinceFact province = parseProvince(rawProvince);
                if (province != null) {
                    provinces.putIfAbsent(province.adcode(), province);
                }
            }
        }
        if (provinces.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "高德行政区划服务未返回省级目录");
        }
        return new NationalCatalog(List.copyOf(provinces.values()), Instant.now());
    }

    private static ProvinceFact parseProvince(JsonNode raw) {
        String adcode = text(raw, "adcode");
        String name = text(raw, "name");
        if (adcode == null || name == null) return null;

        Coordinates provinceCenter = coordinates(text(raw, "center"));
        Map<String, CityFact> cities = new LinkedHashMap<>();
        JsonNode children = raw.path("districts");
        if (children.isArray()) {
            for (JsonNode child : children) {
                if (!"city".equalsIgnoreCase(text(child, "level"))) continue;
                CityFact city = parseCity(child);
                if (city != null) cities.putIfAbsent(city.adcode(), city);
            }
        }

        // Direct-admin municipalities and SARs do not always expose a
        // prefecture-level "city" node. Their provider province fact is the
        // authoritative catalog item, so retain it as the city-level entry.
        if (cities.isEmpty() && isDirectAdminRegion(name)) {
            cities.put(adcode, new CityFact(
                    adcode, name, provinceCenter.longitude(), provinceCenter.latitude()));
        }
        return new ProvinceFact(
                adcode,
                name,
                provinceCenter.longitude(),
                provinceCenter.latitude(),
                List.copyOf(cities.values()));
    }

    private static CityFact parseCity(JsonNode raw) {
        String adcode = text(raw, "adcode");
        String name = text(raw, "name");
        if (adcode == null || name == null) return null;
        Coordinates center = coordinates(text(raw, "center"));
        return new CityFact(adcode, name, center.longitude(), center.latitude());
    }

    private static boolean isDirectAdminRegion(String name) {
        return name.endsWith("市") || name.endsWith("特别行政区");
    }

    private static void verifySuccess(JsonNode payload) {
        if (payload == null) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "高德行政区划服务返回了空响应");
        }
        if (!"1".equals(payload.path("status").asText())) {
            String code = payload.path("infocode").asText("unknown");
            throw new ApiException(
                    HttpStatus.BAD_GATEWAY,
                    "高德行政区划服务请求失败（" + code + "）");
        }
    }

    private void requireConfigured() {
        if (!configured()) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "PROVIDER_NOT_CONFIGURED: 高德行政区划数据源未配置，请设置 AMAP_API_KEY");
        }
    }

    private static String text(JsonNode node, String field) {
        String value = node.path(field).asText("").trim();
        return value.isBlank() || "[]".equals(value) ? null : value;
    }

    private static Coordinates coordinates(String value) {
        if (value == null || !value.contains(",")) return new Coordinates(null, null);
        String[] parts = value.split(",", 2);
        return new Coordinates(decimal(parts[0]), decimal(parts[1]));
    }

    private static BigDecimal decimal(String value) {
        try {
            return new BigDecimal(value.trim());
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private record Coordinates(BigDecimal longitude, BigDecimal latitude) {}

    public record NationalCatalog(List<ProvinceFact> provinces, Instant fetchedAt) {}

    public record ProvinceFact(
            String adcode,
            String name,
            BigDecimal longitude,
            BigDecimal latitude,
            List<CityFact> cities
    ) {}

    public record CityFact(
            String adcode,
            String name,
            BigDecimal longitude,
            BigDecimal latitude
    ) {}
}
