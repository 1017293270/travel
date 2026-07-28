package com.nextstop.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class AnonymousSessionFilter extends OncePerRequestFilter {
    private final SessionService sessionService;

    public AnonymousSessionFilter(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return !uri.startsWith("/api/v1/") || uri.startsWith("/api/v1/admin/");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        boolean explicitBootstrap =
                request.getRequestURI().equals("/api/v1/auth/session");
        boolean safeMethod = request.getMethod().equals("GET")
                || request.getMethod().equals("HEAD")
                || request.getMethod().equals("OPTIONS");
        if (explicitBootstrap || !safeMethod) {
            sessionService.resolveOrCreate(request, response);
        } else {
            sessionService.resolveExisting(request);
        }
        filterChain.doFilter(request, response);
    }
}
