package com.nextstop.auth;

import com.nextstop.common.ApiException;
import com.nextstop.common.Hashing;
import com.nextstop.config.AppProperties;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import org.springframework.scheduling.annotation.Scheduled;
import java.util.Base64;
import java.util.UUID;

@Service
public class SessionService {
    public static final String COOKIE_NAME = "nextstop_session";
    public static final String REQUEST_ATTRIBUTE = UserSession.class.getName();
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserSessionRepository sessions;
    private final AppProperties properties;

    public SessionService(UserSessionRepository sessions, AppProperties properties) {
        this.sessions = sessions;
        this.properties = properties;
    }

    @Transactional
    public UserSession resolveOrCreate(HttpServletRequest request, HttpServletResponse response) {
        UserSession existing = resolveExisting(request);
        if (existing != null) {
            return existing;
        }

        String createdToken = createToken();
        UserSession session = sessions.save(new UserSession(Hashing.sha256(createdToken)));
        ResponseCookie cookie = ResponseCookie.from(COOKIE_NAME, createdToken)
                .httpOnly(true)
                .secure(properties.security().secureCookie())
                .sameSite("Lax")
                .path("/")
                .maxAge(Duration.ofDays(365))
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
        request.setAttribute(REQUEST_ATTRIBUTE, session);
        return session;
    }

    @Transactional
    public UserSession resolveExisting(HttpServletRequest request) {
        String token = cookie(request, COOKIE_NAME);
        if (token == null) return null;
        UserSession existing = sessions.findByTokenHash(Hashing.sha256(token)).orElse(null);
        if (existing != null) {
            existing.touchIfOlderThan(Duration.ofMinutes(15));
            request.setAttribute(REQUEST_ATTRIBUTE, existing);
        }
        return existing;
    }

    public UserSession current(HttpServletRequest request) {
        Object value = request.getAttribute(REQUEST_ATTRIBUTE);
        if (value instanceof UserSession session) {
            return session;
        }
        throw new ApiException(HttpStatus.UNAUTHORIZED, "匿名会话无效，请刷新页面后重试");
    }

    public UserSession currentOrNull(HttpServletRequest request) {
        Object value = request.getAttribute(REQUEST_ATTRIBUTE);
        return value instanceof UserSession session ? session : null;
    }

    @Scheduled(cron = "${app.sessions.cleanup-cron:0 30 3 * * *}", zone = "UTC")
    @Transactional
    public void cleanupUnusedSessions() {
        sessions.deleteUnusedBefore(Instant.now().minus(Duration.ofDays(1)));
    }

    private static String cookie(HttpServletRequest request, String name) {
        if (request.getCookies() == null) {
            return null;
        }
        for (Cookie cookie : request.getCookies()) {
            if (name.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private static String createToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
