package com.nextstop.provider;

import com.fasterxml.jackson.databind.JsonNode;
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
import java.math.RoundingMode;
import java.net.URI;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Read-only adapter for QWeather v7 real-time weather and daily forecast.
 */
@Component
public class QWeatherClient {
    private final String apiKey;
    private final String apiHost;
    private final RestClient client;

    public QWeatherClient(
            @Value("${providers.qweather.api-key:${QWEATHER_API_KEY:}}") String apiKey,
            @Value("${providers.qweather.api-host:${QWEATHER_API_HOST:}}") String apiHost,
            ProviderRestClientFactory clients
    ) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.apiHost = normalizeHost(apiHost);
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(3));
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        this.client = clients.create(requestFactory);
    }

    public boolean configured() {
        return !apiKey.isBlank() && !apiHost.isBlank();
    }

    @CircuitBreaker(name = "qweather")
    @RateLimiter(name = "qweather")
    @Bulkhead(name = "qweather")
    public CurrentWeather current(BigDecimal longitude, BigDecimal latitude) {
        requireConfigured();
        String location = location(longitude, latitude);
        try {
            JsonNode payload = client.get()
                    .uri(apiHost + "/v7/weather/now?location={location}&lang=zh", location)
                    .header("X-QW-Api-Key", apiKey)
                    .retrieve()
                    .body(JsonNode.class);
            verifySuccess(payload);
            JsonNode now = payload.path("now");
            return new CurrentWeather(
                    now.path("text").asText(),
                    integerOrNull(now.path("temp").asText()),
                    integerOrNull(now.path("feelsLike").asText()),
                    integerOrNull(now.path("humidity").asText()),
                    now.path("windDir").asText(null),
                    now.path("windScale").asText(null),
                    parseDateTime(now.path("obsTime").asText()),
                    parseDateTime(payload.path("updateTime").asText()),
                    payload.path("fxLink").asText(null)
            );
        } catch (RestClientResponseException exception) {
            throw providerFailure(exception.getStatusCode().value());
        } catch (ResourceAccessException exception) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "和风天气连接超时");
        }
    }

    @CircuitBreaker(name = "qweather")
    @RateLimiter(name = "qweather")
    @Bulkhead(name = "qweather")
    public Forecast forecast(BigDecimal longitude, BigDecimal latitude) {
        requireConfigured();
        String location = location(longitude, latitude);
        try {
            JsonNode payload = client.get()
                    .uri(apiHost + "/v7/weather/7d?location={location}&lang=zh", location)
                    .header("X-QW-Api-Key", apiKey)
                    .retrieve()
                    .body(JsonNode.class);
            verifySuccess(payload);
            List<ForecastDay> days = new ArrayList<>();
            for (JsonNode raw : payload.path("daily")) {
                days.add(new ForecastDay(
                        raw.path("fxDate").asText(),
                        raw.path("textDay").asText(),
                        raw.path("textNight").asText(),
                        integerOrNull(raw.path("tempMin").asText()),
                        integerOrNull(raw.path("tempMax").asText()),
                        raw.path("precip").asText(null),
                        raw.path("windDirDay").asText(null),
                        raw.path("windScaleDay").asText(null)
                ));
            }
            return new Forecast(
                    List.copyOf(days),
                    parseDateTime(payload.path("updateTime").asText()),
                    payload.path("fxLink").asText(null)
            );
        } catch (RestClientResponseException exception) {
            throw providerFailure(exception.getStatusCode().value());
        } catch (ResourceAccessException exception) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "和风天气连接超时");
        }
    }

    private void requireConfigured() {
        if (!configured()) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "和风天气未配置，请设置 QWEATHER_API_KEY 与 QWEATHER_API_HOST"
            );
        }
    }

    private static void verifySuccess(JsonNode payload) {
        if (payload == null) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "和风天气返回了空响应");
        }
        if (!"200".equals(payload.path("code").asText())) {
            throw new ApiException(
                    HttpStatus.BAD_GATEWAY,
                    "和风天气请求失败（" + payload.path("code").asText("unknown") + "）"
            );
        }
    }

    private static ApiException providerFailure(int status) {
        if (status == 429) {
            return new ApiException(HttpStatus.TOO_MANY_REQUESTS, "和风天气请求过于频繁");
        }
        if (status == 401 || status == 403) {
            return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "和风天气凭据无效");
        }
        return new ApiException(HttpStatus.BAD_GATEWAY, "和风天气暂时不可用");
    }

    private static String normalizeHost(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String candidate = raw.trim().replaceAll("/+$", "");
        if (!candidate.contains("://")) {
            candidate = "https://" + candidate;
        }
        URI uri;
        try {
            uri = URI.create(candidate);
        } catch (IllegalArgumentException exception) {
            return "";
        }
        String host = uri.getHost();
        boolean localHttp = "http".equalsIgnoreCase(uri.getScheme())
                && ("localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host));
        if (!"https".equalsIgnoreCase(uri.getScheme()) && !localHttp) {
            return "";
        }
        return candidate;
    }

    private static String location(BigDecimal longitude, BigDecimal latitude) {
        if (longitude == null || latitude == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "城市缺少可用的经纬度");
        }
        return longitude.setScale(2, RoundingMode.HALF_UP).toPlainString()
                + ","
                + latitude.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static Integer integerOrNull(String raw) {
        try {
            return raw == null || raw.isBlank() ? null : Integer.valueOf(raw);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static OffsetDateTime parseDateTime(String raw) {
        try {
            return raw == null || raw.isBlank() ? null : OffsetDateTime.parse(raw);
        } catch (java.time.format.DateTimeParseException exception) {
            return null;
        }
    }

    public record CurrentWeather(
            String text,
            Integer temperature,
            Integer feelsLike,
            Integer humidity,
            String windDirection,
            String windScale,
            OffsetDateTime observedAt,
            OffsetDateTime updatedAt,
            String sourceUrl
    ) {}

    public record Forecast(
            List<ForecastDay> days,
            OffsetDateTime updatedAt,
            String sourceUrl
    ) {}

    public record ForecastDay(
            String date,
            String textDay,
            String textNight,
            Integer minimumTemperature,
            Integer maximumTemperature,
            String precipitation,
            String windDirection,
            String windScale
    ) {}
}
