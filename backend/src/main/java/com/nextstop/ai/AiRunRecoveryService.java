package com.nextstop.ai;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumSet;

/**
 * Ends orphaned in-memory AI work explicitly. The current schema does not yet
 * persist every provider input required for a safe resume, so failing and
 * unlocking the room is safer than pretending the task can continue.
 */
@Service
public class AiRunRecoveryService implements ApplicationRunner {
    private static final EnumSet<AiRunStatus> ACTIVE =
            EnumSet.of(AiRunStatus.QUEUED, AiRunStatus.RUNNING);

    private final AiRunRepository runs;

    public AiRunRecoveryService(AiRunRepository runs) {
        this.runs = runs;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        runs.findByStatusIn(ACTIVE)
                .forEach(run -> run.fail("服务曾重启，原 AI 任务已安全结束，请重新生成"));
    }

    @Scheduled(
            fixedDelayString = "${app.ai.recovery-delay-ms:60000}",
            initialDelayString = "${app.ai.recovery-initial-delay-ms:300000}")
    @Transactional
    public void recoverStaleRuns() {
        runs.findByStatusInAndUpdatedAtBefore(
                        ACTIVE,
                        Instant.now().minusSeconds(180))
                .forEach(run -> run.fail("AI 任务执行超时，请重新生成"));
    }
}
