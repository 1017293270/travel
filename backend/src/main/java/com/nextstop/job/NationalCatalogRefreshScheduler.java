package com.nextstop.job;

import com.nextstop.provider.AmapDistrictClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class NationalCatalogRefreshScheduler {
    private final AmapDistrictClient amap;
    private final NationalCatalogRefreshQueue queue;

    public NationalCatalogRefreshScheduler(
            AmapDistrictClient amap,
            NationalCatalogRefreshQueue queue
    ) {
        this.amap = amap;
        this.queue = queue;
    }

    /**
     * Re-check the national directory once a month. An unconfigured
     * environment remains quiet and never queues a fake provider task.
     */
    @Scheduled(
            cron = "${app.jobs.national-catalog-cron:0 15 3 1 * *}",
            zone = "Asia/Shanghai")
    public void scheduleMonthlyRefresh() {
        if (amap.configured()) {
            queue.queue();
        }
    }
}
