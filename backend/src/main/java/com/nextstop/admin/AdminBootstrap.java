package com.nextstop.admin;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class AdminBootstrap implements CommandLineRunner {
    private final AdminUserRepository admins;
    private final PasswordEncoder passwordEncoder;
    private final String password;
    private final String username;

    public AdminBootstrap(
            AdminUserRepository admins,
            PasswordEncoder passwordEncoder,
            @Value("${ADMIN_BOOTSTRAP_PASSWORD:}") String password,
            @Value("${ADMIN_BOOTSTRAP_USERNAME:admin}") String username
    ) {
        this.admins = admins;
        this.passwordEncoder = passwordEncoder;
        this.password = password;
        this.username = username;
    }

    @Override
    public void run(String... args) {
        if (!password.isBlank() && admins.findByUsernameIgnoreCase(username).isEmpty()) {
            admins.save(new AdminUser(
                    username,
                    passwordEncoder.encode(password),
                    AdminUser.Role.ADMIN
            ));
        }
    }
}
