package com.nextstop.admin;

import com.nextstop.ai.AiRun;
import com.nextstop.ai.AiRunRepository;
import com.nextstop.catalog.City;
import com.nextstop.catalog.CityRepository;
import com.nextstop.catalog.ContentStatus;
import com.nextstop.catalog.Place;
import com.nextstop.catalog.PlaceRepository;
import com.nextstop.catalog.ProvinceRepository;
import com.nextstop.catalog.TrustedDomain;
import com.nextstop.catalog.TrustedDomainRepository;
import com.nextstop.common.ApiException;
import com.nextstop.common.ApiResponse;
import com.nextstop.common.CursorPage;
import com.nextstop.job.NationalCatalogRefreshQueue;
import com.nextstop.job.SyncJob;
import com.nextstop.job.SyncJobRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {
    private final ProvinceRepository provinces;
    private final CityRepository cities;
    private final PlaceRepository places;
    private final AiRunRepository aiRuns;
    private final SyncJobRepository syncJobs;
    private final TrustedDomainRepository trustedDomains;
    private final AuditLogRepository auditLogs;
    private final ProviderStatusService providerStatuses;
    private final NationalCatalogRefreshQueue nationalCatalogRefresh;
    private final AuditService audit;

    public AdminController(
            ProvinceRepository provinces,
            CityRepository cities,
            PlaceRepository places,
            AiRunRepository aiRuns,
            SyncJobRepository syncJobs,
            TrustedDomainRepository trustedDomains,
            AuditLogRepository auditLogs,
            ProviderStatusService providerStatuses,
            NationalCatalogRefreshQueue nationalCatalogRefresh,
            AuditService audit
    ) {
        this.provinces = provinces;
        this.cities = cities;
        this.places = places;
        this.aiRuns = aiRuns;
        this.syncJobs = syncJobs;
        this.trustedDomains = trustedDomains;
        this.auditLogs = auditLogs;
        this.providerStatuses = providerStatuses;
        this.nationalCatalogRefresh = nationalCatalogRefresh;
        this.audit = audit;
    }

    @GetMapping("/dashboard")
    ApiResponse<DashboardDto> dashboard() {
        return ApiResponse.of(new DashboardDto(
                Map.of(
                        "provinces", provinces.count(),
                        "cities", cities.count(),
                        "places", places.count(),
                        "aiRuns", aiRuns.count(),
                        "syncJobs", syncJobs.count()),
                providerStatuses.all()));
    }

    @GetMapping("/providers")
    ApiResponse<List<ProviderStatusService.ProviderStatusDto>> providers() {
        return ApiResponse.of(providerStatuses.all());
    }

    @GetMapping("/cities")
    ApiResponse<CursorPage<AdminCityDto>> cities(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int cursor,
            @RequestParam(defaultValue = "30") int size
    ) {
        Page<AdminCityDto> page = cities.search(
                null, normalize(q), PageRequest.of(clampPage(cursor), clampSize(size)))
                .map(city -> AdminCityDto.from(city, places.countByCityId(city.getId())));
        return ApiResponse.of(CursorPage.from(page));
    }

    @GetMapping("/places")
    ApiResponse<CursorPage<AdminPlaceDto>> places(
            @RequestParam(required = false) ContentStatus status,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int cursor,
            @RequestParam(defaultValue = "30") int size
    ) {
        Page<AdminPlaceDto> page = places.adminSearch(
                status, normalize(q), PageRequest.of(clampPage(cursor), clampSize(size)))
                .map(AdminPlaceDto::from);
        return ApiResponse.of(CursorPage.from(page));
    }

    @PatchMapping("/reviews/{placeId}")
    @Transactional
    ApiResponse<AdminPlaceDto> review(
            @PathVariable UUID placeId,
            @Valid @RequestBody ReviewRequest input,
            Authentication authentication
    ) {
        Place place = places.findById(placeId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "没有找到这个景点"));
        place.markStatus(input.status());
        audit.record(authentication, "PLACE_REVIEW", "place", placeId.toString());
        return ApiResponse.of(AdminPlaceDto.from(place));
    }

    @PostMapping("/places/{placeId}/refresh")
    @Transactional
    ApiResponse<SyncJobDto> refreshPlace(
            @PathVariable UUID placeId,
            Authentication authentication
    ) {
        if (!places.existsById(placeId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "没有找到这个景点");
        }
        SyncJob job = syncJobs.save(new SyncJob(
                "PLACE_REFRESH", "{\"placeId\":\"" + placeId + "\"}"));
        audit.record(authentication, "QUEUE_REFRESH", "place", placeId.toString());
        return ApiResponse.of(SyncJobDto.from(job));
    }

    @PostMapping("/cities/{cityId}/refresh")
    @Transactional
    ApiResponse<SyncJobDto> refreshCity(
            @PathVariable UUID cityId,
            Authentication authentication
    ) {
        if (!cities.existsById(cityId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "没有找到这座城市");
        }
        SyncJob job = syncJobs.save(new SyncJob(
                "CITY_REFRESH", "{\"cityId\":\"" + cityId + "\"}"));
        audit.record(authentication, "QUEUE_REFRESH", "city", cityId.toString());
        return ApiResponse.of(SyncJobDto.from(job));
    }

    @PostMapping("/catalog/refresh")
    @ResponseStatus(HttpStatus.ACCEPTED)
    ApiResponse<SyncJobDto> refreshNationalCatalog(Authentication authentication) {
        SyncJob job = nationalCatalogRefresh.queue();
        audit.record(authentication, "QUEUE_REFRESH", "national_catalog", "CN");
        return ApiResponse.of(SyncJobDto.from(job));
    }

    @GetMapping("/jobs")
    ApiResponse<CursorPage<SyncJobDto>> jobs(
            @RequestParam(defaultValue = "0") int cursor,
            @RequestParam(defaultValue = "30") int size
    ) {
        return ApiResponse.of(CursorPage.from(
                syncJobs.findAllByOrderByCreatedAtDesc(
                                PageRequest.of(clampPage(cursor), clampSize(size)))
                        .map(SyncJobDto::from)));
    }

    @PostMapping("/jobs/{jobId}/retry")
    @Transactional
    ApiResponse<SyncJobDto> retry(
            @PathVariable UUID jobId,
            Authentication authentication
    ) {
        SyncJob job = syncJobs.findById(jobId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "没有找到同步任务"));
        if (!job.canRetryManually()) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "只有已耗尽自动重试次数的失败任务可以人工重试");
        }
        job.retry();
        audit.record(authentication, "RETRY_SYNC_JOB", "sync_job", jobId.toString());
        return ApiResponse.of(SyncJobDto.from(job));
    }

    @GetMapping("/ai-runs")
    ApiResponse<CursorPage<AiRunDto>> aiRuns(
            @RequestParam(defaultValue = "0") int cursor,
            @RequestParam(defaultValue = "30") int size
    ) {
        return ApiResponse.of(CursorPage.from(
                aiRuns.findAllByOrderByCreatedAtDesc(
                                PageRequest.of(clampPage(cursor), clampSize(size)))
                        .map(AiRunDto::from)));
    }

    @GetMapping("/settings")
    ApiResponse<List<TrustedDomainDto>> settings() {
        return ApiResponse.of(trustedDomains.findAllByOrderByDomainAsc().stream()
                .map(TrustedDomainDto::from)
                .toList());
    }

    @PostMapping("/settings/trusted-domains")
    @Transactional
    ApiResponse<TrustedDomainDto> addTrustedDomain(
            @Valid @RequestBody TrustedDomainRequest input,
            Authentication authentication
    ) {
        String domain = input.domain().trim().toLowerCase();
        TrustedDomain saved = trustedDomains.findByDomainIgnoreCase(domain)
                .orElseGet(() -> trustedDomains.save(new TrustedDomain(domain, input.cityId())));
        audit.record(authentication, "ADD_TRUSTED_DOMAIN", "trusted_domain", saved.getId().toString());
        return ApiResponse.of(TrustedDomainDto.from(saved));
    }

    @GetMapping("/audit-logs")
    ApiResponse<CursorPage<AuditLogDto>> auditLogs(
            @RequestParam(defaultValue = "0") int cursor,
            @RequestParam(defaultValue = "30") int size
    ) {
        return ApiResponse.of(CursorPage.from(
                auditLogs.findAllByOrderByCreatedAtDesc(
                                PageRequest.of(clampPage(cursor), clampSize(size)))
                        .map(AuditLogDto::from)));
    }

    private static int clampPage(int page) {
        return Math.max(page, 0);
    }

    private static int clampSize(int size) {
        return Math.min(Math.max(size, 1), 100);
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public record DashboardDto(
            Map<String, Long> counts,
            List<ProviderStatusService.ProviderStatusDto> providers
    ) {}

    public record ReviewRequest(@NotNull ContentStatus status) {}

    public record TrustedDomainRequest(
            @NotBlank
            @Size(max = 255)
            @Pattern(regexp = "^[a-zA-Z0-9.-]+$")
            String domain,
            UUID cityId
    ) {}

    public record AdminCityDto(
            UUID id,
            String name,
            String provinceName,
            String adcode,
            long placeCount,
            Instant updatedAt
    ) {
        static AdminCityDto from(City city, long placeCount) {
            return new AdminCityDto(
                    city.getId(), city.getName(), city.getProvince().getName(),
                    city.getAdcode(), placeCount, city.getUpdatedAt());
        }
    }

    public record AdminPlaceDto(
            UUID id,
            UUID cityId,
            String cityName,
            String name,
            String category,
            ContentStatus status,
            BigDecimal rating,
            String businessHours,
            BigDecimal ticketPrice,
            String source,
            Instant fetchedAt,
            Instant expiresAt,
            long version
    ) {
        static AdminPlaceDto from(Place place) {
            return new AdminPlaceDto(
                    place.getId(), place.getCity().getId(), place.getCity().getName(),
                    place.getName(), place.getCategory().name(), place.getStatus(),
                    place.getRating(), place.getBusinessHours(), place.getTicketPrice(),
                    place.getSource(), place.getFetchedAt(), place.getExpiresAt(),
                    place.getVersion());
        }
    }

    public record SyncJobDto(
            UUID id,
            String type,
            String status,
            int attempts,
            int maxAttempts,
            String lastError,
            Instant createdAt,
            Instant updatedAt
    ) {
        static SyncJobDto from(SyncJob job) {
            return new SyncJobDto(
                    job.getId(), job.getType(), job.getStatus().name(),
                    job.getAttempts(), job.getMaxAttempts(), job.getLastError(),
                    job.getCreatedAt(), job.getUpdatedAt());
        }
    }

    public record AiRunDto(
            UUID id,
            String roomCode,
            String type,
            String status,
            String provider,
            String model,
            Integer inputTokens,
            Integer outputTokens,
            int totalTokens,
            String error,
            Instant createdAt,
            Instant updatedAt
    ) {
        static AiRunDto from(AiRun run) {
            return new AiRunDto(
                    run.getId(), run.getRoom().getCode(), run.getType(),
                    run.getStatus().name(), run.getProvider(), run.getModel(),
                    run.getInputTokens(), run.getOutputTokens(),
                    java.util.Objects.requireNonNullElse(run.getInputTokens(), 0)
                            + java.util.Objects.requireNonNullElse(run.getOutputTokens(), 0),
                    run.getError(),
                    run.getCreatedAt(), run.getUpdatedAt());
        }
    }

    public record TrustedDomainDto(
            UUID id,
            String domain,
            UUID cityId,
            boolean enabled
    ) {
        static TrustedDomainDto from(TrustedDomain domain) {
            return new TrustedDomainDto(
                    domain.getId(), domain.getDomain(), domain.getCityId(), domain.isEnabled());
        }
    }

    public record AuditLogDto(
            UUID id,
            String actorUsername,
            String action,
            String targetType,
            String targetId,
            Instant createdAt
    ) {
        static AuditLogDto from(AuditLog log) {
            return new AuditLogDto(
                    log.getId(), log.getActorUsername(), log.getAction(),
                    log.getTargetType(), log.getTargetId(), log.getCreatedAt());
        }
    }
}
