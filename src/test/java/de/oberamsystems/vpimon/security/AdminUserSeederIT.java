package de.oberamsystems.vpimon.security;

import static org.assertj.core.api.Assertions.assertThat;

import de.oberamsystems.vpimon.AbstractIntegrationTest;
import de.oberamsystems.vpimon.user.AdminUserSeeder;
import de.oberamsystems.vpimon.user.AppUser;
import de.oberamsystems.vpimon.user.AppUserRepository;
import de.oberamsystems.vpimon.user.UserRole;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(properties = {
        "vpimon.auth.admin-email=SeedAdmin@Example.com",
        "vpimon.auth.admin-password=S3cure-Test-Admin-Pass!"
})
class AdminUserSeederIT extends AbstractIntegrationTest {

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private AdminUserSeeder adminUserSeeder;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void seedsAdminWithArgon2HashAndIsIdempotentOnRerun() {
        AppUser admin = userRepository.findByEmailIgnoreCase("seedadmin@example.com").orElseThrow();

        assertThat(admin.getId()).isNotNull();
        assertThat(admin.getEmail()).isEqualTo("seedadmin@example.com");
        assertThat(admin.getRole()).isEqualTo(UserRole.ADMIN);
        assertThat(admin.isEmailVerified()).isTrue();
        assertThat(admin.isEnabled()).isTrue();
        assertThat(admin.getPasswordHash()).startsWith("$argon2id$");
        assertThat(passwordEncoder.matches("S3cure-Test-Admin-Pass!", admin.getPasswordHash())).isTrue();

        String originalHash = admin.getPasswordHash();
        boolean seededAgain = adminUserSeeder.seedAdminIfConfigured();
        assertThat(seededAgain).isFalse();

        AppUser reloaded = userRepository.findByEmailIgnoreCase("seedadmin@example.com").orElseThrow();
        assertThat(reloaded.getPasswordHash()).isEqualTo(originalHash);
    }
}
