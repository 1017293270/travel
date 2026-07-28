package com.nextstop.auth;

import com.nextstop.common.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final SessionService sessionService;

    public AuthController(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    @GetMapping("/session")
    ApiResponse<Map<String, Object>> session(HttpServletRequest request, CsrfToken csrfToken) {
        UserSession session = sessionService.current(request);
        return ApiResponse.of(Map.of(
                "sessionId", session.getId(),
                "csrfToken", csrfToken.getToken()
        ));
    }
}
