package com.nextstop.readiness;

import java.util.Map;

public final class ReadinessFault extends RuntimeException {
    public enum Code {
        ROOM_NOT_FOUND,
        NOT_MEMBER,
        ROOM_NOT_FULL,
        STALE_REVISION,
        VALIDATION_FAILED,
        IDEMPOTENCY_CONFLICT,
        PREFILL_FAILED,
        PREFILL_EXPIRED,
        PREFILL_PROOF_MISMATCH,
        DESTINATION_NOT_FINAL,
        DESTINATION_MISMATCH,
        ITINERARY_NOT_DRAFT,
        STALE_ITINERARY_DRAFT,
        STALE_PLANNING_INPUT,
        INVALID_TRANSITION
    }

    private final Code code;
    private final int status;
    private final Long currentRevision;
    private final Map<String, Object> details;

    private ReadinessFault(
            Code code,
            int status,
            String message,
            Long currentRevision,
            Map<String, Object> details
    ) {
        super(message);
        this.code = code;
        this.status = status;
        this.currentRevision = currentRevision;
        this.details = details == null ? Map.of() : Map.copyOf(details);
    }

    public static ReadinessFault staleRevision(long currentRevision) {
        return new ReadinessFault(
                Code.STALE_REVISION,
                409,
                "The readiness workspace changed; reload before retrying.",
                currentRevision,
                Map.of());
    }

    public static ReadinessFault of(Code code, int status, String message) {
        return new ReadinessFault(code, status, message, null, Map.of());
    }

    public Code code() { return code; }
    public int status() { return status; }
    public Long currentRevision() { return currentRevision; }
    public Map<String, Object> details() { return details; }
}
