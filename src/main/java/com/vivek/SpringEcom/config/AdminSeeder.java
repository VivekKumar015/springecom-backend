package com.vivek.SpringEcom.config;

import com.vivek.SpringEcom.model.Role;
import com.vivek.SpringEcom.model.User;
import com.vivek.SpringEcom.repo.UserRepo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Makes sure the admin account from ADMIN_EMAIL / ADMIN_PASSWORD exists on every startup.
 *
 * - account missing        -> it is created
 * - account exists         -> role is set to ADMIN and the password is set to the current ADMIN_PASSWORD
 *
 * So changing the two environment variables and restarting is enough to fix an admin login.
 * Nobody can become admin through the public register endpoint.
 */
@Component
public class AdminSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminSeeder.class);

    private final UserRepo userRepo;
    private final PasswordEncoder passwordEncoder;
    private final String adminName;
    private final String adminEmail;
    private final String adminPassword;

    public AdminSeeder(UserRepo userRepo,
                       PasswordEncoder passwordEncoder,
                       @Value("${app.admin.name}") String adminName,
                       @Value("${app.admin.email}") String adminEmail,
                       @Value("${app.admin.password}") String adminPassword) {
        this.userRepo = userRepo;
        this.passwordEncoder = passwordEncoder;
        this.adminName = adminName.trim();
        // trim: an accidental space in the environment variable must not break the login
        this.adminEmail = adminEmail.trim().toLowerCase();
        this.adminPassword = adminPassword.trim();
    }

    @Override
    public void run(String... args) {
        Optional<User> existing = userRepo.findByEmail(adminEmail);

        if (existing.isEmpty()) {
            User admin = User.builder()
                    .name(adminName)
                    .email(adminEmail)
                    .password(passwordEncoder.encode(adminPassword))
                    .role(Role.ADMIN)
                    .build();
            userRepo.save(admin);
            log.info("Admin account created: {}", adminEmail);
            return;
        }

        User admin = existing.get();
        boolean changed = false;

        if (admin.getRole() != Role.ADMIN) {
            admin.setRole(Role.ADMIN);
            changed = true;
        }
        if (!passwordEncoder.matches(adminPassword, admin.getPassword())) {
            admin.setPassword(passwordEncoder.encode(adminPassword));
            changed = true;
        }

        if (changed) {
            userRepo.save(admin);
            log.info("Admin account updated from the environment variables: {}", adminEmail);
        } else {
            log.info("Admin account is ready: {}", adminEmail);
        }
    }
}