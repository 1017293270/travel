package com.nextstop.admin;

import com.nextstop.common.ApiException;
import com.nextstop.common.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminAuthController {
    private final AdminUserRepository admins;
    private final PasswordEncoder passwordEncoder;

    public AdminAuthController(AdminUserRepository admins, PasswordEncoder passwordEncoder) {
        this.admins = admins;
        this.passwordEncoder = passwordEncoder;
    }

    @PostMapping({"/login", "/auth/login"})
    ApiResponse<Map<String, Object>> login(
            @Valid @RequestBody LoginRequest input,
            HttpServletRequest request
    ) {
        AdminUser admin = admins.findByUsernameIgnoreCase(input.username())
                .filter(AdminUser::isActive)
                .filter(value -> passwordEncoder.matches(input.password(), value.getPasswordHash()))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "管理员账号或密码错误"));
        HttpSession httpSession = request.getSession(true);
        if (!httpSession.isNew()) {
            request.changeSessionId();
            httpSession = request.getSession(false);
        }
        httpSession.setAttribute(AdminSessionAuthenticationFilter.SESSION_KEY, admin.getId().toString());
        return ApiResponse.of(Map.of(
                "username", admin.getUsername(),
                "role", admin.getRole().name()
        ));
    }

    @PostMapping({"/logout", "/auth/logout"})
    ApiResponse<Map<String, Boolean>> logout(HttpServletRequest request) {
        if (request.getSession(false) != null) {
            request.getSession(false).invalidate();
        }
        return ApiResponse.of(Map.of("loggedOut", true));
    }

    public record LoginRequest(@NotBlank String username, @NotBlank String password) {}
}
