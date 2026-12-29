package com.campuscare.config;

import com.campuscare.entity.Role;
import com.campuscare.entity.User;
import com.campuscare.repository.UserRepository;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class DataInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final boolean demoDataEnabled;
    private final String demoSeedPassword;
    private final String bootstrapAdminLoginId;
    private final String bootstrapAdminName;
    private final String bootstrapAdminEmail;
    private final String bootstrapAdminPassword;

    public DataInitializer(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.demo-data.enabled:false}") boolean demoDataEnabled,
            @Value("${app.demo-data.password:}") String demoSeedPassword,
            @Value("${app.bootstrap-admin.login-id:}") String bootstrapAdminLoginId,
            @Value("${app.bootstrap-admin.name:}") String bootstrapAdminName,
            @Value("${app.bootstrap-admin.email:}") String bootstrapAdminEmail,
            @Value("${app.bootstrap-admin.password:}") String bootstrapAdminPassword) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.demoDataEnabled = demoDataEnabled;
        this.demoSeedPassword = demoSeedPassword;
        this.bootstrapAdminLoginId = bootstrapAdminLoginId;
        this.bootstrapAdminName = bootstrapAdminName;
        this.bootstrapAdminEmail = bootstrapAdminEmail;
        this.bootstrapAdminPassword = bootstrapAdminPassword;
    }

    @Override
    public void run(String... args) {
        if (userRepository.count() > 0) {
            log.info("Users table is not empty — skipping seed data");
            return;
        }

        if (!demoDataEnabled) {
            provisionInitialAdmin();
            return;
        }

        if (demoSeedPassword == null || demoSeedPassword.isBlank()) {
            throw new IllegalStateException("Set DEMO_SEED_PASSWORD to seed local demo accounts.");
        }
        String encodedPassword = passwordEncoder.encode(demoSeedPassword);

        List<User> users = List.of(
                buildUser("DEMO-STU-001", "Demo Student One", "demo.student1@example.test",
                        Role.STUDENT, "CSE", 4, encodedPassword),
                buildUser("DEMO-STU-002", "Demo Student Two", "demo.student2@example.test",
                        Role.STUDENT, "CSE", 4, encodedPassword),
                buildUser("DEMO-STU-003", "Demo Student Three", "demo.student3@example.test",
                        Role.STUDENT, "CSE", 4, encodedPassword),
                buildUser("DEMO-STU-004", "Demo Student Four", "demo.student4@example.test",
                        Role.STUDENT, "CSE", 4, encodedPassword),
                buildUser("DEMO-MENTOR-001", "Demo Mentor One", "demo.mentor1@example.test",
                        Role.MENTOR, "CSE", null, encodedPassword),
                buildUser("DEMO-MENTOR-002", "Demo Mentor Two", "demo.mentor2@example.test",
                        Role.MENTOR, "CSE", null, encodedPassword),
                buildUser("DEMO-HOD-001", "Demo HOD", "demo.hod@example.test",
                        Role.HOD, "CSE", null, encodedPassword),
                buildUser("DEMO-ADMIN-001", "Demo Admin", "demo.admin@example.test",
                        Role.ADMIN, "ADMINISTRATION", null, encodedPassword)
        );

        userRepository.saveAll(users);
        log.info("Seeded {} users into empty users table", users.size());
    }

    private void provisionInitialAdmin() {
        if (isBlank(bootstrapAdminLoginId) || isBlank(bootstrapAdminName)
                || isBlank(bootstrapAdminEmail) || isBlank(bootstrapAdminPassword)) {
            throw new IllegalStateException(
                    "The users table is empty. Set the BOOTSTRAP_ADMIN_* environment variables to provision Admin.");
        }
        if (!bootstrapAdminPassword.matches("^(?=.*[A-Za-z])(?=.*\\d)(?=.*[^A-Za-z\\d]).{12,}$")) {
            throw new IllegalStateException("BOOTSTRAP_ADMIN_PASSWORD must be at least 12 characters "
                    + "and include a letter, digit, and symbol.");
        }
        userRepository.save(User.builder()
                .loginId(bootstrapAdminLoginId.trim())
                .name(bootstrapAdminName.trim())
                .email(bootstrapAdminEmail.trim())
                .password(passwordEncoder.encode(bootstrapAdminPassword))
                .role(Role.ADMIN)
                .department("ADMINISTRATION")
                .enabled(true)
                .firstLogin(true)
                .build());
        log.info("Provisioned initial Admin account; first-login password change is required");
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private User buildUser(
            String loginId,
            String name,
            String email,
            Role role,
            String department,
            Integer year,
            String encodedPassword) {

        return User.builder()
                .loginId(loginId)
                .name(name)
                .email(email)
                .password(encodedPassword)
                .role(role)
                .department(department)
                .year(year)
                .enabled(true)
                .firstLogin(true)
                .build();
    }
}
