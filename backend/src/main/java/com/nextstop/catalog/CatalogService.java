package com.nextstop.catalog;

import com.nextstop.common.ApiException;
import com.nextstop.common.CursorPage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.UUID;

@Service
public class CatalogService {
    private final ProvinceRepository provinces;
    private final CityRepository cities;
    private final PlaceRepository places;
    private final PlacePhotoRepository photos;
    private final PlaceVerificationReadService verifications;
    private final CatalogRefreshQueue refreshQueue;

    public CatalogService(
            ProvinceRepository provinces,
            CityRepository cities,
            PlaceRepository places,
            PlacePhotoRepository photos,
            PlaceVerificationReadService verifications,
            CatalogRefreshQueue refreshQueue
    ) {
        this.provinces = provinces;
        this.cities = cities;
        this.places = places;
        this.photos = photos;
        this.verifications = verifications;
        this.refreshQueue = refreshQueue;
    }

    public List<ProvinceDto> provinces() {
        return provinces.findAllByOrderBySortOrderAsc().stream().map(ProvinceDto::from).toList();
    }

    public CursorPage<CityDto> cities(UUID provinceId, String query, String cursor, int size) {
        int page = parseCursor(cursor);
        Page<CityDto> result = cities.search(
                provinceId,
                normalize(query),
                PageRequest.of(page, Math.min(Math.max(size, 1), 100))
        ).map(CityDto::from);
        return CursorPage.from(result);
    }

    @Transactional(readOnly = true)
    public CityDto city(UUID id) {
        return CityDto.from(cities.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "没有找到这座城市")));
    }

    public CursorPage<PlaceDto> places(UUID cityId, PlaceCategory category, String cursor, int size) {
        if (!cities.existsById(cityId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "没有找到这座城市");
        }
        Page<Place> entities = places.findForCity(
                cityId, category,
                PageRequest.of(parseCursor(cursor), Math.min(Math.max(size, 1), 100)));
        boolean needsRefresh = entities.isEmpty()
                || entities.getContent().stream().anyMatch(place -> place.isStale(Instant.now()));
        String refreshStatus = needsRefresh ? refreshQueue.queueCity(cityId) : null;
        List<UUID> placeIds = entities.getContent().stream().map(Place::getId).toList();
        Map<UUID, List<PhotoDto>> photoMap = placeIds.isEmpty()
                ? Map.of()
                : photos.findForPlaces(placeIds).stream()
                        .collect(Collectors.groupingBy(
                                PlacePhoto::getPlaceId,
                                Collectors.mapping(PhotoDto::from, Collectors.toList())));
        Map<UUID, LatestVerificationDto> verificationMap =
                verifications.latestFor(placeIds);
        Page<PlaceDto> result = entities.map(place ->
                PlaceDto.from(
                        place,
                        photoMap.getOrDefault(place.getId(), List.of()),
                        verificationMap.get(place.getId())
                ));
        return CursorPage.from(result, refreshStatus);
    }

    @Transactional(readOnly = true)
    public PlaceDto place(UUID id) {
        Place place = places.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "没有找到这个地点"));
        List<PhotoDto> placePhotos = photos.findByPlaceIdOrderBySortOrderAsc(id)
                .stream().map(PhotoDto::from).toList();
        return PlaceDto.from(
                place,
                placePhotos,
                verifications.latestFor(id).orElse(null)
        );
    }

    private static int parseCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) return 0;
        try {
            int value = Integer.parseInt(cursor);
            if (value < 0) throw new NumberFormatException();
            return value;
        } catch (NumberFormatException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "分页游标无效");
        }
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public record ProvinceDto(UUID id, String adcode, String name, String shortName) {
        static ProvinceDto from(Province province) {
            return new ProvinceDto(
                    province.getId(), province.getAdcode(), province.getName(), province.getShortName());
        }
    }

    public record CityDto(
            UUID id,
            UUID provinceId,
            String provinceName,
            String adcode,
            String name,
            String description,
            String imageUrl,
            String recommendedSeasons,
            java.math.BigDecimal longitude,
            java.math.BigDecimal latitude,
            String summary,
            String bestSeason,
            Instant updatedAt
    ) {
        static CityDto from(City city) {
            return new CityDto(
                    city.getId(), city.getProvince().getId(), city.getProvince().getName(),
                    city.getAdcode(), city.getName(), city.getDescription(), city.getImageUrl(),
                    city.getRecommendedSeasons(), city.getLongitude(), city.getLatitude(),
                    city.getDescription(), city.getRecommendedSeasons(),
                    city.getUpdatedAt());
        }
    }

    public record PhotoDto(UUID id, String url, String source) {
        static PhotoDto from(PlacePhoto photo) {
            return new PhotoDto(photo.getId(), photo.getUrl(), photo.getSource());
        }
    }

    public record PlaceDto(
            UUID id,
            UUID cityId,
            String cityName,
            String provider,
            String providerPlaceId,
            String name,
            PlaceCategory category,
            String address,
            java.math.BigDecimal longitude,
            java.math.BigDecimal latitude,
            String summary,
            String businessHours,
            java.math.BigDecimal ticketPrice,
            java.math.BigDecimal rating,
            ContentStatus status,
            String source,
            String sourceUrl,
            Instant fetchedAt,
            Instant expiresAt,
            boolean stale,
            String description,
            String openingHours,
            ContentStatus contentStatus,
            java.math.BigDecimal confidence,
            List<PhotoDto> photos,
            LatestVerificationDto latestVerification
    ) {
        static PlaceDto from(
                Place place,
                List<PhotoDto> photos,
                LatestVerificationDto latestVerification
        ) {
            return new PlaceDto(
                    place.getId(), place.getCity().getId(), place.getCity().getName(),
                    place.getProvider(), place.getProviderPlaceId(), place.getName(),
                    place.getCategory(), place.getAddress(), place.getLongitude(), place.getLatitude(),
                    place.getSummary(), place.getBusinessHours(), place.getTicketPrice(), place.getRating(),
                    place.getStatus(), place.getSource(), place.getSourceUrl(),
                    place.getFetchedAt(), place.getExpiresAt(), place.isStale(Instant.now()),
                    place.getSummary(), place.getBusinessHours(), place.getStatus(),
                    place.getConfidence(), photos, latestVerification);
        }
    }
}
