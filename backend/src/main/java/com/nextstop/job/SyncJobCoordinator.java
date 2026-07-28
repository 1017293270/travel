package com.nextstop.job;

import com.nextstop.common.ApiException;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class SyncJobCoordinator {
    private final SyncJobRepository jobs;

    public SyncJobCoordinator(SyncJobRepository jobs) {
        this.jobs = jobs;
    }

    @Transactional
    public UUID claim() {
        return jobs.findReady(Instant.now(), PageRequest.of(0, 1)).stream()
                .findFirst()
                .map(job -> {
                    job.running();
                    return job.getId();
                })
                .orElse(null);
    }

    @Transactional(readOnly = true)
    public SyncJob get(UUID id) {
        return jobs.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "没有找到同步任务"));
    }

    @Transactional
    public void succeed(UUID id) {
        jobs.findById(id).ifPresent(SyncJob::succeed);
    }

    @Transactional
    public void fail(UUID id, String error) {
        jobs.findById(id).ifPresent(job -> job.fail(error));
    }

    @Transactional
    public void deferForLock(UUID id) {
        jobs.findById(id).ifPresent(SyncJob::deferForLock);
    }

    @Scheduled(
            fixedDelayString = "${app.jobs.recovery-delay-ms:60000}",
            initialDelayString = "${app.jobs.recovery-initial-delay-ms:10000}")
    @Transactional
    public void recoverStaleRuns() {
        jobs.findByStatusAndUpdatedAtBefore(
                        SyncJobStatus.RUNNING,
                        Instant.now().minusSeconds(300))
                .forEach(SyncJob::recoverStaleRun);
    }
}
