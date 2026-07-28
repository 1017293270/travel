package com.nextstop.common;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Adds non-sensitive correlation fields to structured logs.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestCorrelationFilter extends OncePerRequestFilter {
    private static final Pattern SAFE_REQUEST_ID =
            Pattern.compile("[A-Za-z0-9._-]{1,80}");
    private static final Pattern ROOM_CODE =
            Pattern.compile("/api/v1/rooms/([A-Za-z0-9]{4,12})(?:/|$)");
    private static final Pattern AI_JOB =
            Pattern.compile("/api/v1/ai/jobs/([0-9a-fA-F-]{36})(?:/|$)");

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String requestId = requestId(request.getHeader("X-Request-ID"));
        response.setHeader("X-Request-ID", requestId);
        MDC.put("requestId", requestId);
        try {
            putRoomHash(request.getRequestURI());
            putJobId(request.getRequestURI());
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove("requestId");
            MDC.remove("roomCodeHash");
            MDC.remove("jobId");
        }
    }

    private static String requestId(String candidate) {
        if (candidate != null && SAFE_REQUEST_ID.matcher(candidate).matches()) {
            return candidate;
        }
        return UUID.randomUUID().toString();
    }

    private static void putRoomHash(String path) {
        Matcher matcher = ROOM_CODE.matcher(path);
        if (matcher.find()) {
            MDC.put(
                    "roomCodeHash",
                    Hashing.sha256(matcher.group(1).toUpperCase()).substring(0, 16));
        }
    }

    private static void putJobId(String path) {
        Matcher matcher = AI_JOB.matcher(path);
        if (matcher.find()) {
            MDC.put("jobId", matcher.group(1).toLowerCase());
        }
    }
}
