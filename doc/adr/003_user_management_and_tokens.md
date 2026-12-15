# ADR 003: Single-Use Hashed Tokens, Self-Registration, and Mailpit Local Testing

### Status
Accepted

### Context
`US05` introduces self-registration with mandatory email verification before first login, password reset via email, authenticated account self-service (`/account`), and admin user management (`/admin/users`). Token handling must resist database-leak replay, token reuse, and account enumeration, while local development needs a zero-config way to inspect outgoing verification and reset emails.

### Decision
1. **Single-Use Hashed Tokens (`user_token`)**:
   - Store verification (`EMAIL_VERIFICATION`, 24h) and reset (`PASSWORD_RESET`, 30m) tokens in `user_token` with `ON DELETE CASCADE` referencing `app_user(id)`.
   - Generate 256-bit `SecureRandom` URL-safe tokens (`TokenGenerator`), transmit the raw token only inside the email link, and persist **only its SHA-256 hex digest** in `user_token.token_hash`.
   - Enforce single-use by stamping `used_at` and invalidating any other unused tokens of the same type for that user on issuance or consumption.
2. **Enumeration-Safe Auth Flows & Toggleable Registration**:
   - Gate public registration behind `vpimon.auth.registration-enabled` (default `true`).
   - Return identical generic confirmation messages on `/register`, `/resend-verification`, and `/forgot-password` regardless of whether an email already exists.
3. **Admin Safeguards**:
   - Prevent administrators from disabling, demoting, or deleting their own currently signed-in account in `UserManagementService` and hide self-destructive buttons in `/admin/users`.
4. **Email Delivery & Local Mailpit**:
   - Use `spring-boot-starter-mail` behind an `EmailService` interface (`SmtpEmailService`) configured via environment variables (`SPRING_MAIL_*`, `VPIMON_MAIL_FROM`, `VPIMON_BASE_URL`).
   - Add `axllent/mailpit` to `docker-compose.yml` (SMTP `1025`, Web UI `8025`) for local inspection, and mock `EmailService` in integration tests (`@MockitoBean`).

### Consequences & Trade-offs
- **Benefits**: Leaking `user_token` rows cannot hijack accounts; email flows are testable locally via Mailpit and fast/deterministic in CI without external SMTP; existing PostgreSQL instances upgrade atomically via `migration_2026-12-15_2.sql`.
- **Trade-offs**: Synchronous SMTP delivery during registration/reset requests; production deployments with high volume may later move `EmailService` dispatch to `@Async` or an outbox queue.
