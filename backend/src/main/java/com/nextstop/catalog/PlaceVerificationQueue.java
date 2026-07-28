package com.nextstop.catalog;

import com.nextstop.ai.MiniMaxWebSearchClient;
import com.nextstop.common.ApiException;
import com.nextstop.job.SyncJob;
import com.nextstop.job.SyncJobRepository;
import com.nextstop.job.SyncJobStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;

import java.util.EnumSet;
import java.util.UUID;

@Service
public class PlaceVerificationQueue {
    public static final String TYPE = "PLACE_WEB_VERIFY";
    private static final EnumSet<SyncJobStatus> ACTIVE_STATUSES = EnumSet.of(
            SyncJobStatus.QUEUED,
            SyncJobStatus.RUNNING,
            SyncJobStatus.RETRY_WAIT
    );

    private final SyncJobRepository jobs;
    private final PlaceRepository places;
    private final MiniMaxWebSearchClient webSearch;

    public PlaceVerificationQueue(
            SyncJobRepository jobs,
            PlaceRepository places,
            MiniMaxWebSearchClient webSearch
    ) {
        this.jobs = jobs;
        this.places = places;
        this.webSearch = webSearch;
    }

    @Transactional
    public synchronized SyncJob queue(UUID placeId) {
        if (!webSearch.configured()) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "MiniMax 未配置，无法创建联网核验任务"
            );
        }
        if (!places.existsById(placeId)) {
            throw new ApiException(
                    HttpStatus.NOT_FOUND,
                    "没有找到这个地点"
            );
        }
        String payload = "{\"placeId\":\"" + placeId + "\"}";
        return jobs
                .findFirstByTypeAndPayloadJsonAndStatusInOrderByCreatedAtDesc(
                        TYPE,
                        payload,
                        ACTIVE_STATUSES
                )
                .orElseGet(() -> jobs.save(new SyncJob(TYPE, payload)));
    }
}
