package com.nextstop.job;

public enum SyncJobStatus {
    QUEUED,
    RUNNING,
    SUCCEEDED,
    RETRY_WAIT,
    NEEDS_MANUAL_RETRY,
    CANCELLED
}
