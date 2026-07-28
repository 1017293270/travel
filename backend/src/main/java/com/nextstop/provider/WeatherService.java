package com.nextstop.provider;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nextstop.catalog.City;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.function.Supplier;

/**
 * QWeather read-through cache. Redis failures deliberately fall back to the
 * provider call so weather outages never affect room collaboration.
 */
@Service
public class WeatherService {
    private static final Duration CURRENT_TTL = Duration.ofMinutes(15);
    private static final Duration FORECAST_TTL = Duration.ofHours(6);

    private final QWeatherClient client;
    private final ObjectProvider<StringRedisTemplate> redisProvider;
    private final ObjectMapper mapper;

    public WeatherService(
            QWeatherClient client,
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

    public QWeatherClient.CurrentWeather current(City city) {
        return current(
                city.getAdcode(),
                city.getLongitude(),
                city.getLatitude());
    }

    public QWeatherClient.CurrentWeather current(
            String cacheId,
            BigDecimal longitude,
            BigDecimal latitude
    ) {
        return cached(
                "nextstop:weather:now:" + cacheId,
                CURRENT_TTL,
                QWeatherClient.CurrentWeather.class,
                () -> client.current(longitude, latitude));
    }

    public QWeatherClient.Forecast forecast(City city) {
        return forecast(
                city.getAdcode(),
                city.getLongitude(),
                city.getLatitude());
    }

    public QWeatherClient.Forecast forecast(
            String cacheId,
            BigDecimal longitude,
            BigDecimal latitude
    ) {
        return cached(
                "nextstop:weather:forecast:" + cacheId,
                FORECAST_TTL,
                QWeatherClient.Forecast.class,
                () -> client.forecast(longitude, latitude));
    }

    private <T> T cached(
            String key,
            Duration ttl,
            Class<T> type,
            Supplier<T> loader
    ) {
        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (redis != null) {
            try {
                String value = redis.opsForValue().get(key);
                if (value != null && !value.isBlank()) {
                    return mapper.readValue(value, type);
                }
            } catch (RuntimeException | JsonProcessingException ignored) {
                // Provider access remains available when Redis is down or a
                // stale cache entry cannot be decoded.
            }
        }
        T loaded = loader.get();
        if (redis != null) {
            try {
                redis.opsForValue().set(key, mapper.writeValueAsString(loaded), ttl);
            } catch (RuntimeException | JsonProcessingException ignored) {
                // A cache write is optional and must not fail the request.
            }
        }
        return loaded;
    }
}
