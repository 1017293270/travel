package com.nextstop.catalog;

import com.nextstop.common.ApiResponse;
import com.nextstop.common.CursorPage;
import com.nextstop.auth.SessionService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/catalog")
public class CatalogController {
    private final CatalogService catalog;
    private final SessionService sessions;
    private final CatalogRefreshGuard refreshGuard;
    private final CatalogRefreshQueue refreshQueue;

    public CatalogController(
            CatalogService catalog,
            SessionService sessions,
            CatalogRefreshGuard refreshGuard,
            CatalogRefreshQueue refreshQueue
    ) {
        this.catalog = catalog;
        this.sessions = sessions;
        this.refreshGuard = refreshGuard;
        this.refreshQueue = refreshQueue;
    }

    @GetMapping("/provinces")
    ApiResponse<List<CatalogService.ProvinceDto>> provinces() {
        return ApiResponse.of(catalog.provinces());
    }

    @GetMapping("/cities")
    ApiResponse<CursorPage<CatalogService.CityDto>> cities(
            @RequestParam(required = false) UUID provinceId,
            @RequestParam(required = false, name = "q") String query,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "30") int size
    ) {
        return ApiResponse.of(catalog.cities(provinceId, query, cursor, size));
    }

    @GetMapping("/cities/{cityId}")
    ApiResponse<CatalogService.CityDto> city(@PathVariable UUID cityId) {
        return ApiResponse.of(catalog.city(cityId));
    }

    @GetMapping("/cities/{cityId}/places")
    ApiResponse<CursorPage<CatalogService.PlaceDto>> places(
            @PathVariable UUID cityId,
            @RequestParam(required = false) PlaceCategory category,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.of(catalog.places(cityId, category, cursor, size));
    }

    @GetMapping("/places/{placeId}")
    ApiResponse<CatalogService.PlaceDto> place(@PathVariable UUID placeId) {
        return ApiResponse.of(catalog.place(placeId));
    }

    @PostMapping("/places/{placeId}/refresh")
    ResponseEntity<ApiResponse<CatalogRefreshQueue.RefreshJobDto>> refreshPlace(
            @PathVariable UUID placeId,
            HttpServletRequest request
    ) {
        refreshGuard.check(sessions.current(request), placeId);
        CatalogRefreshQueue.RefreshJobDto job = refreshQueue.queuePlace(placeId);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.of(job));
    }
}
