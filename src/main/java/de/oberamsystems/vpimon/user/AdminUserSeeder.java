package de.oberamsystems.vpimon.user;

import de.oberamsystems.vpimon.config.AuthProperties;
import de.oberamsystems.vpimon.config.TimeZoneConfig;
import java.time.OffsetDateTime;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Component
@RequiredArgsConstructor
public class AdminUserSeeder implements ApplicationRunner {

    private final AuthProperties authProperties;
    private final AppUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TimeZoneConfig timeZoneConfig;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        seedAdminIfConfigured();
    }

    @Transactional
    public boolean seedAdminIfConfigured() {
        String rawEmail = authProperties.getAdminEmail();
        String rawPassword = authProperties.getAdminPassword();
        if (rawEmail == null || rawEmail.isBlank() || rawPassword == null || rawPassword.isBlank()) {
            log.info("Initial admin account seeding skipped (VPIMON_ADMIN_EMAIL / VPIMON_ADMIN_PASSWORD not set)");
            return false;
        }

        String normalizedEmail = rawEmail.trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            log.info("Initial admin account already exists for {}; skipping seed", normalizedEmail);
            return false;
        }

        OffsetDateTime now = OffsetDateTime.now(timeZoneConfig.getZoneId());
        AppUser admin = new AppUser();
        admin.setEmail(normalizedEmail);
        admin.setPasswordHash(passwordEncoder.encode(rawPassword));
        admin.setRole(UserRole.ADMIN);
        admin.setEmailVerified(true);
        admin.setEnabled(true);
        admin.setCreatedAt(now);
        admin.setUpdatedAt(now);

        userRepository.save(admin);
        log.info("Provisioned initial ADMIN account for {}", normalizedEmail);
        return true;
    }
}
