package com.nextstop.admin;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

@Component
public class AdminSessionAuthenticationFilter extends OncePerRequestFilter {
    public static final String SESSION_KEY = "nextstop_admin_user_id";
    private final AdminUserRepository admins;

    public AdminSessionAuthenticationFilter(AdminUserRepository admins) {
        this.admins = admins;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        if (request.getSession(false) != null
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            Object id = request.getSession(false).getAttribute(SESSION_KEY);
            if (id instanceof String value) {
                try {
                    admins.findById(UUID.fromString(value))
                            .filter(AdminUser::isActive)
                            .ifPresent(admin -> {
                                var authority = new SimpleGrantedAuthority("ROLE_" + admin.getRole().name());
                                var auth = UsernamePasswordAuthenticationToken.authenticated(
                                        admin.getUsername(), null, List.of(authority));
                                SecurityContextHolder.getContext().setAuthentication(auth);
                            });
                } catch (IllegalArgumentException ignored) {
                    request.getSession(false).removeAttribute(SESSION_KEY);
                }
            }
        }
        filterChain.doFilter(request, response);
    }
}
