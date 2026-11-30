package com.kezara.platform.config;

import com.kezara.platform.domain.Enums.Role;
import com.kezara.platform.domain.User;
import com.kezara.platform.repo.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Creates the first ADMIN account from environment variables, only when the users table is empty. */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final AppProperties props;

    public AdminBootstrap(UserRepository users, PasswordEncoder encoder, AppProperties props) {
        this.users = users;
        this.encoder = encoder;
        this.props = props;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (users.count() > 0) {
            return;
        }
        AppProperties.Bootstrap b = props.bootstrap();
        if (isBlank(b.adminEmail()) || isBlank(b.adminPassword())) {
            log.warn("No users exist and ADMIN_EMAIL / ADMIN_PASSWORD are not set: nobody can sign in to the admin area.");
            return;
        }
        if (b.adminPassword().length() < 10) {
            throw new IllegalStateException("ADMIN_PASSWORD must be at least 10 characters");
        }
        User u = new User();
        u.setFullName(isBlank(b.adminName()) ? "Administrator" : b.adminName().trim());
        u.setEmail(b.adminEmail().trim().toLowerCase());
        u.setPasswordHash(encoder.encode(b.adminPassword()));
        u.setRole(Role.ADMIN);
        users.save(u);
        log.info("Created first admin account {}. Remove ADMIN_PASSWORD from the environment now.", u.getEmail());
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
