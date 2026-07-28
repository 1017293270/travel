package com.nextstop.job;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class CatalogRefreshLock {
    private static final Duration LEASE = Duration.ofMinutes(3);
    private static final DefaultRedisScript<Long> RELEASE_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then "
                    + "return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    private final ObjectProvider<StringRedisTemplate> redisProvider;
    private final ObjectMapper mapper;
    private final ConcurrentHashMap<String, LocalLease> localLocks = new ConcurrentHashMap<>();
    private volatile Instant redisRetryAfter = Instant.EPOCH;

    public CatalogRefreshLock(
            ObjectProvider<StringRedisTemplate> redisProvider,
            ObjectMapper mapper
    ) {
        this.redisProvider = redisProvider;
        this.mapper = mapper;
    }

    public LockHandle tryAcquire(SyncJob job) {
        String target = target(job);
        if (target == null) return LockHandle.noLock();
        String key = "nextstop:catalog-lock:" + target;
        String token = UUID.randomUUID().toString();
        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (redis != null && !redisRetryAfter.isAfter(Instant.now())) {
            try {
                Boolean acquired = redis.opsForValue().setIfAbsent(key, token, LEASE);
                if (Boolean.TRUE.equals(acquired)) {
                    return new LockHandle(key, token, true, false);
                }
                return null;
            } catch (RuntimeException unavailable) {
                redisRetryAfter = Instant.now().plusSeconds(60);
            }
        }
        return acquireLocal(key, token);
    }

    public void release(LockHandle handle) {
        if (handle == null || handle.noop()) return;
        if (handle.redis()) {
            StringRedisTemplate redis = redisProvider.getIfAvailable();
            if (redis == null) return;
            try {
                redis.execute(RELEASE_SCRIPT, List.of(handle.key()), handle.token());
            } catch (RuntimeException ignored) {
                redisRetryAfter = Instant.now().plusSeconds(60);
            }
        } else {
            localLocks.computeIfPresent(handle.key(), (ignored, lease) ->
                    lease.token().equals(handle.token()) ? null : lease);
        }
    }

    private LockHandle acquireLocal(String key, String token) {
        Instant now = Instant.now();
        LocalLease selected = localLocks.compute(key, (ignored, previous) -> {
            if (previous == null || !previous.expiresAt().isAfter(now)) {
                return new LocalLease(token, now.plus(LEASE));
            }
            return previous;
        });
        return selected.token().equals(token)
                ? new LockHandle(key, token, false, false)
                : null;
    }

    private String target(SyncJob job) {
        try {
            var payload = mapper.readTree(job.getPayloadJson());
            return switch (job.getType()) {
                case "CITY_REFRESH" -> "city:" + payload.path("cityId").asText();
                case "PLACE_REFRESH" -> "place:" + payload.path("placeId").asText();
                case "PLACE_WEB_VERIFY" ->
                        "place-web-verify:" + payload.path("placeId").asText();
                case "NATIONAL_CATALOG_REFRESH" -> "national";
                default -> null;
            };
        } catch (Exception invalidPayload) {
            return null;
        }
    }

    private record LocalLease(String token, Instant expiresAt) {}

    public record LockHandle(String key, String token, boolean redis, boolean noop) {
        static LockHandle noLock() {
            return new LockHandle("", "", false, true);
        }
    }
}
