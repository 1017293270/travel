package com.nextstop.job;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nextstop.catalog.PlaceCategory;
import com.nextstop.catalog.PlaceVerificationService;
import com.nextstop.common.ApiException;
import com.nextstop.provider.AmapDistrictClient;
import com.nextstop.provider.AmapPlaceClient;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class CatalogSyncService {
    private final ObjectMapper mapper;
    private final CatalogSyncPersistence persistence;
    private final AmapPlaceClient amap;
    private final AmapDistrictClient districts;
    private final PlaceVerificationService placeVerification;

    public CatalogSyncService(
            ObjectMapper mapper,
            CatalogSyncPersistence persistence,
            AmapPlaceClient amap,
            AmapDistrictClient districts,
            PlaceVerificationService placeVerification
    ) {
        this.mapper = mapper;
        this.persistence = persistence;
        this.amap = amap;
        this.districts = districts;
        this.placeVerification = placeVerification;
    }

    public void process(SyncJob job) {
        JsonNode payload = payload(job.getPayloadJson());
        switch (job.getType()) {
            case "PLACE_REFRESH" ->
                    refreshPlace(uuid(payload, "placeId"));
            case "CITY_REFRESH" ->
                    refreshCity(uuid(payload, "cityId"));
            case "NATIONAL_CATALOG_REFRESH" ->
                    refreshNationalCatalog();
            case "PLACE_WEB_VERIFY" ->
                    placeVerification.verify(uuid(payload, "placeId"));
            default -> throw new ApiException(
                    HttpStatus.UNPROCESSABLE_ENTITY, "不支持的同步任务类型");
        }
    }

    public void refreshPlace(UUID placeId) {
        CatalogSyncPersistence.PlaceRefreshRequest request =
                persistence.placeRefreshRequest(placeId);
        AmapPlaceClient.PlaceFact fact =
                amap.detail(request.providerPlaceId(), request.category());
        persistence.applyPlaceFact(placeId, fact);
    }

    public void refreshCity(UUID cityId) {
        String adcode = persistence.cityAdcode(cityId);
        List<AmapPlaceClient.PlaceFact> facts = new ArrayList<>();
        for (PlaceCategory category : List.of(
                PlaceCategory.ATTRACTION, PlaceCategory.FOOD, PlaceCategory.EXPERIENCE)) {
            facts.addAll(amap.search(adcode, category, 1, 25).items());
        }
        persistence.applyCityFacts(cityId, facts);
    }

    public CatalogSyncPersistence.DirectorySyncResult refreshNationalCatalog() {
        AmapDistrictClient.NationalCatalog catalog = districts.fetchNationalCatalog();
        return persistence.upsertNationalCatalog(catalog);
    }

    private JsonNode payload(String json) {
        try {
            return mapper.readTree(json);
        } catch (JsonProcessingException exception) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "同步任务参数无效");
        }
    }

    private static UUID uuid(JsonNode payload, String field) {
        try {
            return UUID.fromString(payload.path(field).asText());
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "同步任务缺少 " + field);
        }
    }
}
