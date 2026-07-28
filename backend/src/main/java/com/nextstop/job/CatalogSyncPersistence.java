package com.nextstop.job;

import com.nextstop.catalog.City;
import com.nextstop.catalog.CityRepository;
import com.nextstop.catalog.Place;
import com.nextstop.catalog.PlaceCategory;
import com.nextstop.catalog.PlacePhoto;
import com.nextstop.catalog.PlacePhotoRepository;
import com.nextstop.catalog.PlaceRepository;
import com.nextstop.catalog.Province;
import com.nextstop.catalog.ProvinceRepository;
import com.nextstop.common.ApiException;
import com.nextstop.provider.AmapDistrictClient;
import com.nextstop.provider.AmapPlaceClient;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Transaction boundary for catalog synchronization. Provider HTTP calls are
 * intentionally performed by {@link CatalogSyncService} outside this class.
 */
@Service
public class CatalogSyncPersistence {
    private final ProvinceRepository provinces;
    private final CityRepository cities;
    private final PlaceRepository places;
    private final PlacePhotoRepository photos;

    public CatalogSyncPersistence(
            ProvinceRepository provinces,
            CityRepository cities,
            PlaceRepository places,
            PlacePhotoRepository photos
    ) {
        this.provinces = provinces;
        this.cities = cities;
        this.places = places;
        this.photos = photos;
    }

    @Transactional(readOnly = true)
    public PlaceRefreshRequest placeRefreshRequest(UUID placeId) {
        Place place = places.findById(placeId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "没有找到这个地点"));
        if (!"AMAP".equalsIgnoreCase(place.getProvider())) {
            throw new ApiException(HttpStatus.CONFLICT, "这个地点不支持通过高德重新核验");
        }
        return new PlaceRefreshRequest(
                place.getProviderPlaceId(),
                place.getCategory());
    }

    @Transactional
    public void applyPlaceFact(UUID placeId, AmapPlaceClient.PlaceFact fact) {
        Place place = places.findById(placeId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "没有找到这个地点"));
        place.refreshProviderFacts(
                fact.name(), fact.category(), fact.address(), fact.longitude(), fact.latitude(),
                fact.rating(), fact.estimatedCost(), fact.businessHours(), fact.tag(), fact.fetchedAt());
        replacePhotos(place, fact.photoUrls());
    }

    @Transactional(readOnly = true)
    public String cityAdcode(UUID cityId) {
        return cities.findById(cityId)
                .map(City::getAdcode)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "没有找到这座城市"));
    }

    @Transactional
    public void applyCityFacts(UUID cityId, List<AmapPlaceClient.PlaceFact> facts) {
        City city = cities.findById(cityId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "没有找到这座城市"));
        for (AmapPlaceClient.PlaceFact fact : facts) {
            Place place = places.findByProviderAndProviderPlaceId("AMAP", fact.providerPlaceId())
                    .orElseGet(() -> new Place(
                            city, "AMAP", fact.providerPlaceId(), fact.name(),
                            fact.category(), "AMAP"));
            place.refreshProviderFacts(
                    fact.name(), fact.category(), fact.address(), fact.longitude(), fact.latitude(),
                    fact.rating(), fact.estimatedCost(), fact.businessHours(), fact.tag(), fact.fetchedAt());
            Place saved = places.save(place);
            replacePhotos(saved, fact.photoUrls());
        }
    }

    @Transactional
    public DirectorySyncResult upsertNationalCatalog(AmapDistrictClient.NationalCatalog catalog) {
        int createdProvinces = 0;
        int updatedProvinces = 0;
        int createdCities = 0;
        int updatedCities = 0;
        int sortOrder = 0;

        for (AmapDistrictClient.ProvinceFact fact : catalog.provinces()) {
            sortOrder++;
            Province province = provinces.findByAdcode(fact.adcode()).orElse(null);
            if (province == null) {
                province = provinces.save(new Province(
                        fact.adcode(),
                        fact.name(),
                        shortName(fact.name()),
                        sortOrder));
                createdProvinces++;
            } else {
                province.updateDirectory(fact.name(), sortOrder);
                updatedProvinces++;
            }

            for (AmapDistrictClient.CityFact cityFact : fact.cities()) {
                City city = cities.findByAdcode(cityFact.adcode()).orElse(null);
                if (city == null) {
                    city = new City(
                            province,
                            cityFact.adcode(),
                            cityFact.name(),
                            cityFact.longitude(),
                            cityFact.latitude());
                    city.updateDirectory(
                            province,
                            cityFact.name(),
                            cityFact.longitude(),
                            cityFact.latitude(),
                            catalog.fetchedAt());
                    cities.save(city);
                    createdCities++;
                } else {
                    city.updateDirectory(
                            province,
                            cityFact.name(),
                            cityFact.longitude(),
                            cityFact.latitude(),
                            catalog.fetchedAt());
                    updatedCities++;
                }
            }
        }
        return new DirectorySyncResult(
                createdProvinces,
                updatedProvinces,
                createdCities,
                updatedCities,
                catalog.fetchedAt());
    }

    private void replacePhotos(Place place, List<String> photoUrls) {
        if (place.getId() != null) {
            photos.deleteByPlaceId(place.getId());
        }
        int order = 0;
        for (String url : photoUrls) {
            photos.save(new PlacePhoto(place, url, "AMAP", order++));
        }
    }

    static String shortName(String name) {
        if (name == null || name.isBlank()) return "";
        return name
                .replace("广西壮族自治区", "广西")
                .replace("宁夏回族自治区", "宁夏")
                .replace("新疆维吾尔自治区", "新疆")
                .replace("内蒙古自治区", "内蒙古")
                .replace("西藏自治区", "西藏")
                .replace("香港特别行政区", "香港")
                .replace("澳门特别行政区", "澳门")
                .replaceAll("[省市]$", "");
    }

    public record PlaceRefreshRequest(
            String providerPlaceId,
            PlaceCategory category
    ) {}

    public record DirectorySyncResult(
            int createdProvinces,
            int updatedProvinces,
            int createdCities,
            int updatedCities,
            Instant fetchedAt
    ) {}
}
