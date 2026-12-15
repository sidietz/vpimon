package de.oberamsystems.vpimon.user;

import de.oberamsystems.vpimon.config.AuthProperties;
import de.oberamsystems.vpimon.config.TimeZoneConfig;
import de.oberamsystems.vpimon.config.VpimonMailProperties;
import de.oberamsystems.vpimon.mail.EmailService;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserManagementService {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final AppUserRepository userRepository;
    private final UserTokenRepository tokenRepository;
    private final TokenGenerator tokenGenerator;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final AuthProperties authProperties;
    private final VpimonMailProperties mailProperties;
    private final TimeZoneConfig timeZoneConfig;

    @Transactional
    public void register(String rawEmail, String password, String confirmPassword) {
        if (!authProperties.isRegistrationEnabled()) {
            throw new UserManagementException("Public registration is currently disabled.");
        }

        String normalizedEmail = validateAndNormalizeEmail(rawEmail);
        validateNewPassword(password, confirmPassword);

        Optional<AppUser> existingOpt = userRepository.findByEmailIgnoreCase(normalizedEmail);
        if (existingOpt.isPresent()) {
            // Enumeration-safe: if unverified & enabled, silently re-send verification; if verified, no-op.
            AppUser existing = existingOpt.get();
            if (!existing.isEmailVerified() && existing.isEnabled()) {
                issueAndSendVerificationToken(existing);
            }
            return;
        }

        OffsetDateTime now = now();
        AppUser user = new AppUser();
        user.setEmail(normalizedEmail);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setRole(UserRole.USER);
        user.setEmailVerified(false);
        user.setEnabled(true);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        userRepository.save(user);

        issueAndSendVerificationToken(user);
    }

    @Transactional
    public void verifyEmail(String rawToken) {
        UserToken token = findValidToken(rawToken, TokenType.EMAIL_VERIFICATION);
        OffsetDateTime now = now();

        AppUser user = token.getUser();
        user.setEmailVerified(true);
        user.setUpdatedAt(now);
        userRepository.save(user);

        token.setUsedAt(now);
        tokenRepository.save(token);
        invalidateOtherTokens(user.getId(), TokenType.EMAIL_VERIFICATION, token.getId(), now);
    }

    @Transactional
    public void resendVerificationEmail(String rawEmail) {
        if (rawEmail == null || rawEmail.isBlank()) {
            return;
        }
        String normalizedEmail = rawEmail.trim().toLowerCase(Locale.ROOT);
        userRepository.findByEmailIgnoreCase(normalizedEmail)
                .filter(u -> u.isEnabled() && !u.isEmailVerified())
                .ifPresent(this::issueAndSendVerificationToken);
    }

    @Transactional
    public void requestPasswordReset(String rawEmail) {
        if (rawEmail == null || rawEmail.isBlank()) {
            return;
        }
        String normalizedEmail = rawEmail.trim().toLowerCase(Locale.ROOT);
        userRepository.findByEmailIgnoreCase(normalizedEmail)
                .filter(AppUser::isEnabled)
                .ifPresent(this::issueAndSendPasswordResetToken);
    }

    @Transactional(readOnly = true)
    public boolean isResetTokenValid(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return false;
        }
        String hash = tokenGenerator.sha256Hex(rawToken.trim());
        OffsetDateTime now = now();
        return tokenRepository.findByTokenHashAndTokenType(hash, TokenType.PASSWORD_RESET)
                .filter(t -> t.getUsedAt() == null && t.getExpiresAt().isAfter(now))
                .isPresent();
    }

    @Transactional
    public void resetPassword(String rawToken, String newPassword, String confirmPassword) {
        validateNewPassword(newPassword, confirmPassword);
        UserToken token = findValidToken(rawToken, TokenType.PASSWORD_RESET);
        OffsetDateTime now = now();

        AppUser user = token.getUser();
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setUpdatedAt(now);
        userRepository.save(user);

        token.setUsedAt(now);
        tokenRepository.save(token);
        invalidateOtherTokens(user.getId(), TokenType.PASSWORD_RESET, token.getId(), now);
    }

    @Transactional(readOnly = true)
    public AppUser getUserById(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new UserManagementException("User account not found."));
    }

    @Transactional
    public void changePassword(UUID userId, String currentPassword, String newPassword, String confirmPassword) {
        AppUser user = getUserById(userId);
        if (currentPassword == null || !passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new UserManagementException("Current password is incorrect.");
        }
        validateNewPassword(newPassword, confirmPassword);
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setUpdatedAt(now());
        userRepository.save(user);
    }

    @Transactional
    public void deleteOwnAccount(UUID userId, String currentPassword) {
        AppUser user = getUserById(userId);
        if (currentPassword == null || !passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new UserManagementException("Password is incorrect. Account was not deleted.");
        }
        userRepository.delete(user);
    }

    @Transactional(readOnly = true)
    public List<AppUser> listAllUsers() {
        return userRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt"));
    }

    @Transactional
    public void setUserEnabled(UUID targetUserId, boolean enabled, UUID actingAdminId) {
        if (!enabled && targetUserId.equals(actingAdminId)) {
            throw new UserManagementException("You cannot disable your own administrator account.");
        }
        AppUser target = getUserById(targetUserId);
        target.setEnabled(enabled);
        target.setUpdatedAt(now());
        userRepository.save(target);
    }

    @Transactional
    public void changeUserRole(UUID targetUserId, UserRole newRole, UUID actingAdminId) {
        if (newRole == null) {
            throw new UserManagementException("Role is required.");
        }
        if (targetUserId.equals(actingAdminId) && newRole != UserRole.ADMIN) {
            throw new UserManagementException("You cannot demote your own administrator account.");
        }
        AppUser target = getUserById(targetUserId);
        target.setRole(newRole);
        target.setUpdatedAt(now());
        userRepository.save(target);
    }

    @Transactional
    public void deleteUserByAdmin(UUID targetUserId, UUID actingAdminId) {
        if (targetUserId.equals(actingAdminId)) {
            throw new UserManagementException("You cannot delete your own administrator account.");
        }
        AppUser target = getUserById(targetUserId);
        userRepository.delete(target);
    }

    private void issueAndSendVerificationToken(AppUser user) {
        OffsetDateTime now = now();
        invalidateOtherTokens(user.getId(), TokenType.EMAIL_VERIFICATION, null, now);

        String rawToken = tokenGenerator.generateRawToken();
        UserToken token = new UserToken();
        token.setUser(user);
        token.setTokenType(TokenType.EMAIL_VERIFICATION);
        token.setTokenHash(tokenGenerator.sha256Hex(rawToken));
        token.setCreatedAt(now);
        token.setExpiresAt(now.plusHours(authProperties.getVerificationTokenHours()));
        tokenRepository.save(token);

        String url = buildLink("/verify-email", rawToken);
        emailService.sendVerificationEmail(user.getEmail(), url);
    }

    private void issueAndSendPasswordResetToken(AppUser user) {
        OffsetDateTime now = now();
        invalidateOtherTokens(user.getId(), TokenType.PASSWORD_RESET, null, now);

        String rawToken = tokenGenerator.generateRawToken();
        UserToken token = new UserToken();
        token.setUser(user);
        token.setTokenType(TokenType.PASSWORD_RESET);
        token.setTokenHash(tokenGenerator.sha256Hex(rawToken));
        token.setCreatedAt(now);
        token.setExpiresAt(now.plusMinutes(authProperties.getPasswordResetTokenMinutes()));
        tokenRepository.save(token);

        String url = buildLink("/reset-password", rawToken);
        emailService.sendPasswordResetEmail(user.getEmail(), url);
    }

    private UserToken findValidToken(String rawToken, TokenType type) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new UserManagementException("This link is invalid or has expired.");
        }
        String hash = tokenGenerator.sha256Hex(rawToken.trim());
        UserToken token = tokenRepository.findByTokenHashAndTokenType(hash, type)
                .orElseThrow(() -> new UserManagementException("This link is invalid or has expired."));
        if (token.getUsedAt() != null || !token.getExpiresAt().isAfter(now())) {
            throw new UserManagementException("This link is invalid or has expired.");
        }
        return token;
    }

    private void invalidateOtherTokens(UUID userId, TokenType type, UUID excludeTokenId, OffsetDateTime now) {
        List<UserToken> active = tokenRepository.findByUserIdAndTokenTypeAndUsedAtIsNull(userId, type);
        for (UserToken t : active) {
            if (excludeTokenId == null || !excludeTokenId.equals(t.getId())) {
                t.setUsedAt(now);
            }
        }
        if (!active.isEmpty()) {
            tokenRepository.saveAll(active);
        }
    }

    private String validateAndNormalizeEmail(String rawEmail) {
        if (rawEmail == null || rawEmail.isBlank()) {
            throw new UserManagementException("Please enter a valid email address.");
        }
        String normalized = rawEmail.trim().toLowerCase(Locale.ROOT);
        if (normalized.length() > 254 || !EMAIL_PATTERN.matcher(normalized).matches()) {
            throw new UserManagementException("Please enter a valid email address.");
        }
        return normalized;
    }

    private void validateNewPassword(String password, String confirmPassword) {
        int minLen = authProperties.getMinPasswordLength();
        if (password == null || password.length() < minLen) {
            throw new UserManagementException(
                    "Password must be at least " + minLen + " characters long.");
        }
        if (!password.equals(confirmPassword)) {
            throw new UserManagementException("Passwords do not match.");
        }
    }

    private String buildLink(String path, String rawToken) {
        String base = mailProperties.getBaseUrl();
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + path + "?token=" + URLEncoder.encode(rawToken, StandardCharsets.UTF_8);
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(timeZoneConfig.getZoneId());
    }
}
