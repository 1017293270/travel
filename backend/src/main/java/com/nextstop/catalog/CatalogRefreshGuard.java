package com.nextstop.catalog;

import com.nextstop.auth.UserSession;
import com.nextstop.common.ApiException;
import com.nextstop.room.TripMemberRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class CatalogRefreshGuard {
    private final TripMemberRepository members;
    private final ConcurrentHashMap<UUID, Instant> cooldowns = new ConcurrentHashMap<>();

    public CatalogRefreshGuard(TripMemberRepository members) {
        this.members = members;
    }

    public void check(UserSession session, UUID placeId) {
        if (!members.existsBySessionId(session.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "加入旅行房间后才能手动核验地点");
        }
        Instant now = Instant.now();
        AtomicBoolean allowed = new AtomicBoolean(false);
        cooldowns.compute(placeId, (ignored, previous) -> {
            if (previous == null || !previous.isAfter(now)) {
                allowed.set(true);
                return now.plusSeconds(60);
            }
            return previous;
        });
        if (!allowed.get()) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "这个地点刚刚核验过，请稍后再试");
        }
    }
}
