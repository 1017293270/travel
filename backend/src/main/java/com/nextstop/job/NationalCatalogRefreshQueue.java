package com.nextstop.job;

import com.nextstop.common.ApiException;
import com.nextstop.provider.AmapDistrictClient;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;

@Service
public class NationalCatalogRefreshQueue {
    public static final String TYPE = "NATIONAL_CATALOG_REFRESH";
    public static final String PAYLOAD = "{}";

    private static final EnumSet<SyncJobStatus> ACTIVE_STATUSES = EnumSet.of(
            SyncJobStatus.QUEUED,
            SyncJobStatus.RUNNING,
            SyncJobStatus.RETRY_WAIT);

    private final SyncJobRepository jobs;
    private final AmapDistrictClient amap;

    public NationalCatalogRefreshQueue(
            SyncJobRepository jobs,
            AmapDistrictClient amap
    ) {
        this.jobs = jobs;
        this.amap = amap;
    }

    @Transactional
    public synchronized SyncJob queue() {
        if (!amap.configured()) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "PROVIDER_NOT_CONFIGURED: 高德行政区划数据源未配置，请设置 AMAP_API_KEY");
        }
        return jobs.findFirstByTypeAndPayloadJsonAndStatusInOrderByCreatedAtDesc(
                        TYPE, PAYLOAD, ACTIVE_STATUSES)
                .orElseGet(() -> jobs.save(new SyncJob(TYPE, PAYLOAD)));
    }
}
