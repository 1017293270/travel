package com.nextstop.provider;

import com.nextstop.catalog.City;
import com.nextstop.catalog.CityRepository;
import com.nextstop.common.ApiException;
import com.nextstop.common.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/catalog/cities")
public class CityWeatherController {
    private final CityRepository cities;
    private final WeatherService weather;

    public CityWeatherController(CityRepository cities, WeatherService weather) {
        this.cities = cities;
        this.weather = weather;
    }

    @GetMapping("/{cityId}/weather")
    ApiResponse<CityWeatherDto> weather(@PathVariable UUID cityId) {
        City city = cities.findById(cityId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "没有找到这座城市"));
        if (!weather.configured()) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "和风天气未配置，请设置 QWEATHER_API_KEY 与 QWEATHER_API_HOST");
        }
        QWeatherClient.CurrentWeather current = weather.current(city);
        QWeatherClient.Forecast forecast = weather.forecast(city);
        return ApiResponse.of(new CityWeatherDto(
                "QWEATHER", city.getId(), current, forecast));
    }

    public record CityWeatherDto(
            String provider,
            UUID cityId,
            QWeatherClient.CurrentWeather current,
            QWeatherClient.Forecast forecast
    ) {}
}
