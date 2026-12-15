package de.oberamsystems.vpimon.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

import de.oberamsystems.vpimon.AbstractIntegrationTest;
import de.oberamsystems.vpimon.mail.EmailService;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

class UserManagementServiceIT extends AbstractIntegrationTest {

    @Autowired
    private UserManagementService userManagementService;

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private UserTokenRepository tokenRepository;

    @Autowired
    private TokenGenerator tokenGenerator;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private EmailService emailService;

    @Test
    void registersUserSendsVerificationAndActivatesOnValidToken() {
        String email = "new-reg-user@example.com";
        userManagementService.register(email, "VeryStrongPass123!", "VeryStrongPass123!");

        AppUser created = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(created.getRole()).isEqualTo(UserRole.USER);
        assertThat(created.isEmailVerified()).isFalse();
        assertThat(created.isEnabled()).isTrue();
        assertThat(created.getPasswordHash()).startsWith("$argon2id$");

        ArgumentCaptor<String> urlCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService, atLeastOnce()).sendVerificationEmail(eq(email), urlCaptor.capture());
        String rawToken = extractTokenParam(urlCaptor.getValue());

        // Raw token is NOT stored in DB — only SHA-256 hash
        assertThat(tokenRepository.findByTokenHashAndTokenType(rawToken, TokenType.EMAIL_VERIFICATION)).isEmpty();
        assertThat(tokenRepository.findByTokenHashAndTokenType(
                tokenGenerator.sha256Hex(rawToken), TokenType.EMAIL_VERIFICATION)).isPresent();

        userManagementService.verifyEmail(rawToken);

        AppUser verified = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(verified.isEmailVerified()).isTrue();

        // Single-use: reusing the token fails
        assertThatThrownBy(() -> userManagementService.verifyEmail(rawToken))
                .isInstanceOf(UserManagementException.class)
                .hasMessageContaining("invalid or has expired");
    }

    @Test
    void passwordResetUpdatesPasswordAndRejectsReusedOrExpiredToken() {
        String email = "reset-flow-user@example.com";
        AppUser user = createVerifiedUser(email, "InitialStrongPass1!", UserRole.USER);

        userManagementService.requestPasswordReset(email);

        ArgumentCaptor<String> urlCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService, atLeastOnce()).sendPasswordResetEmail(eq(email), urlCaptor.capture());
        String rawToken = extractTokenParam(urlCaptor.getValue());

        assertThat(userManagementService.isResetTokenValid(rawToken)).isTrue();

        userManagementService.resetPassword(rawToken, "BrandNewStrongPass2!", "BrandNewStrongPass2!");

        AppUser updated = userRepository.findById(user.getId()).orElseThrow();
        assertThat(passwordEncoder.matches("BrandNewStrongPass2!", updated.getPasswordHash())).isTrue();
        assertThat(userManagementService.isResetTokenValid(rawToken)).isFalse();

        // Reusing reset token fails
        assertThatThrownBy(() -> userManagementService.resetPassword(rawToken, "AnotherPass3456!", "AnotherPass3456!"))
                .isInstanceOf(UserManagementException.class);

        // Expired token fails
        UserToken expired = new UserToken();
        expired.setUser(updated);
        expired.setTokenType(TokenType.PASSWORD_RESET);
        String expiredRaw = tokenGenerator.generateRawToken();
        expired.setTokenHash(tokenGenerator.sha256Hex(expiredRaw));
        expired.setCreatedAt(OffsetDateTime.now(getAppZoneId()).minusHours(2));
        expired.setExpiresAt(OffsetDateTime.now(getAppZoneId()).minusMinutes(5));
        tokenRepository.save(expired);

        assertThat(userManagementService.isResetTokenValid(expiredRaw)).isFalse();
        assertThatThrownBy(() -> userManagementService.resetPassword(expiredRaw, "AnotherPass3456!", "AnotherPass3456!"))
                .isInstanceOf(UserManagementException.class);
    }

    @Test
    void accountPasswordChangeAndSelfDeleteCascadeTokens() {
        AppUser user = createVerifiedUser("self-service@example.com", "OriginalPass1234!", UserRole.USER);

        assertThatThrownBy(() -> userManagementService.changePassword(
                user.getId(), "WrongCurrentPass!", "UpdatedPass12345!", "UpdatedPass12345!"))
                .isInstanceOf(UserManagementException.class);

        userManagementService.changePassword(
                user.getId(), "OriginalPass1234!", "UpdatedPass12345!", "UpdatedPass12345!");

        AppUser changed = userRepository.findById(user.getId()).orElseThrow();
        assertThat(passwordEncoder.matches("UpdatedPass12345!", changed.getPasswordHash())).isTrue();

        userManagementService.deleteOwnAccount(user.getId(), "UpdatedPass12345!");
        assertThat(userRepository.findById(user.getId())).isEmpty();
    }

    @Test
    void adminOperationsSupportRoleToggleDeleteAndBlockSelfLockout() {
        AppUser admin = createVerifiedUser("admin-guard@example.com", "AdminStrongPass12!", UserRole.ADMIN);
        AppUser target = createVerifiedUser("member-target@example.com", "MemberStrongPass1!", UserRole.USER);

        // Self-lockout guards
        assertThatThrownBy(() -> userManagementService.setUserEnabled(admin.getId(), false, admin.getId()))
                .isInstanceOf(UserManagementException.class)
                .hasMessageContaining("disable your own");
        assertThatThrownBy(() -> userManagementService.changeUserRole(admin.getId(), UserRole.USER, admin.getId()))
                .isInstanceOf(UserManagementException.class)
                .hasMessageContaining("demote your own");
        assertThatThrownBy(() -> userManagementService.deleteUserByAdmin(admin.getId(), admin.getId()))
                .isInstanceOf(UserManagementException.class)
                .hasMessageContaining("delete your own");

        // Valid admin actions on another user
        userManagementService.changeUserRole(target.getId(), UserRole.ADMIN, admin.getId());
        assertThat(userRepository.findById(target.getId()).orElseThrow().getRole()).isEqualTo(UserRole.ADMIN);

        userManagementService.setUserEnabled(target.getId(), false, admin.getId());
        assertThat(userRepository.findById(target.getId()).orElseThrow().isEnabled()).isFalse();

        userManagementService.deleteUserByAdmin(target.getId(), admin.getId());
        assertThat(userRepository.findById(target.getId())).isEmpty();
    }

    private AppUser createVerifiedUser(String email, String rawPassword, UserRole role) {
        OffsetDateTime now = OffsetDateTime.now(getAppZoneId());
        AppUser user = new AppUser();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        user.setRole(role);
        user.setEmailVerified(true);
        user.setEnabled(true);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        return userRepository.save(user);
    }

    private String extractTokenParam(String url) {
        String query = URI.create(url).getRawQuery();
        for (String pair : query.split("&")) {
            String[] parts = pair.split("=", 2);
            if ("token".equals(parts[0]) && parts.length == 2) {
                return URLDecoder.decode(parts[1], StandardCharsets.UTF_8);
            }
        }
        throw new IllegalStateException("No token query param in URL: " + url);
    }
}
