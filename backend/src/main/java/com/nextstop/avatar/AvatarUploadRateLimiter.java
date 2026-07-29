package com.nextstop.avatar;

import com.nextstop.common.ApiException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Component
final class AvatarUploadRateLimiter {
    private static final long MAX_UPLOADS_PER_HOUR = 5;
    private final StringRedisTemplate redis;

    AvatarUploadRateLimiter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    void requireAllowed(UUID memberId) {
        try {
            long hour = Instant.now().truncatedTo(ChronoUnit.HOURS).getEpochSecond();
            String key = "rate:avatar:" + memberId + ":" + hour;
            Long count = redis.opsForValue().increment(key);
            if (count != null && count == 1) {
                redis.expire(key, Duration.ofHours(2));
            }
            if (count != null && count > MAX_UPLOADS_PER_HOUR) {
                throw new ApiException(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "头像更新太频繁，请稍后再试");
            }
        } catch (ApiException exception) {
            throw exception;
        } catch (RuntimeException redisUnavailable) {
            // Redis is a protective layer, not a hard dependency for room identity.
            // Nginx still applies a coarse per-IP limit while Redis recovers.
        }
    }
}
