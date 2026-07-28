package com.nextstop.catalog;

import com.nextstop.job.SyncJob;
import com.nextstop.job.SyncJobRepository;
import com.nextstop.job.SyncJobStatus;
import com.nextstop.provider.AmapPlaceClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumSet;
import java.util.UUID;
import com.nextstop.common.ApiException;
import org.springframework.http.HttpStatus;

@Service
public class CatalogRefreshQueue {
    private final SyncJobRepository jobs;
    private final AmapPlaceClient amap;
    private final PlaceRepository places;

    public CatalogRefreshQueue(
            SyncJobRepository jobs,
            AmapPlaceClient amap,
            PlaceRepository places
    ) {
        this.jobs = jobs;
        this.amap = amap;
        this.places = places;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public synchronized String queueCity(UUID cityId) {
        if (!amap.configured()) return "PROVIDER_NOT_CONFIGURED";
        String payload = "{\"cityId\":\"" + cityId + "\"}";
        if (jobs.existsByTypeAndPayloadJsonAndStatusIn(
                "CITY_REFRESH",
                payload,
                EnumSet.of(
                        SyncJobStatus.QUEUED,
                        SyncJobStatus.RUNNING,
                        SyncJobStatus.RETRY_WAIT))) {
            return "UPDATING";
        }
        if (jobs.countByTypeAndPayloadJsonAndCreatedAtAfter(
                "CITY_REFRESH", payload, Instant.now().minusSeconds(300)) >= 1) {
            return "RECENTLY_UPDATED";
        }
        jobs.save(new SyncJob("CITY_REFRESH", payload));
        return "UPDATING";
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public synchronized RefreshJobDto queuePlace(UUID placeId) {
        if (!places.existsById(placeId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "没有找到这个地点");
        }
        if (!amap.configured()) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "高德数据源未配置，请先在服务端设置 AMAP_API_KEY");
        }
        String payload = "{\"placeId\":\"" + placeId + "\"}";
        SyncJob job = jobs
                .findFirstByTypeAndPayloadJsonAndStatusInOrderByCreatedAtDesc(
                        "PLACE_REFRESH",
                        payload,
                        EnumSet.of(
                                SyncJobStatus.QUEUED,
                                SyncJobStatus.RUNNING,
                                SyncJobStatus.RETRY_WAIT))
                .orElseGet(() -> jobs.save(new SyncJob("PLACE_REFRESH", payload)));
        return new RefreshJobDto(job.getId(), job.getStatus().name(), job.getType());
    }

    public record RefreshJobDto(UUID id, String status, String type) {}
}
