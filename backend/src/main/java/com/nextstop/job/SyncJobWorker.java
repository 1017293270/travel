package com.nextstop.job;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class SyncJobWorker {
    private final SyncJobCoordinator coordinator;
    private final CatalogSyncService catalog;
    private final CatalogRefreshLock locks;

    public SyncJobWorker(
            SyncJobCoordinator coordinator,
            CatalogSyncService catalog,
            CatalogRefreshLock locks
    ) {
        this.coordinator = coordinator;
        this.catalog = catalog;
        this.locks = locks;
    }

    @Scheduled(fixedDelayString = "${app.jobs.poll-delay-ms:5000}")
    public void poll() {
        UUID id = coordinator.claim();
        if (id == null) return;
        SyncJob job = coordinator.get(id);
        CatalogRefreshLock.LockHandle lock = locks.tryAcquire(job);
        if (lock == null) {
            coordinator.deferForLock(id);
            return;
        }
        try {
            catalog.process(job);
            coordinator.succeed(id);
        } catch (Exception exception) {
            coordinator.fail(id, safeMessage(exception));
        } finally {
            locks.release(lock);
        }
    }

    private static String safeMessage(Exception exception) {
        String message = exception.getMessage();
        if (message == null || message.isBlank()) return "同步失败";
        message = message.replaceAll("(?i)(key|token|bearer)[=: ]+\\S+", "$1=***");
        return message.length() > 1000 ? message.substring(0, 1000) : message;
    }
}
