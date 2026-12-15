# Implementation Plan — US05: User Management, Self-Registration and Password Reset

**User Story:** [`US05-user-management.md`](../spec/US05-user-management.md)  
**Date:** 2026-12-15  
**Status:** Implemented (v0.0.1)

## Goal
Implement self-registration with mandatory email verification, enumeration-safe password reset via email, authenticated account self-service, an admin user management console (`/admin/users`), and a local Mailpit service in Docker Compose per [`US05-user-management.md`](../spec/US05-user-management.md) and [`AGENTS.md`](../../AGENTS.md).

---

## Proposed Changes

### 1. Build Dependencies, Mailpit & Configuration
- **[`build.gradle`](../../build.gradle)**
  - Add `implementation 'org.springframework.boot:spring-boot-starter-mail'`.
- **[`docker-compose.yml`](../../docker-compose.yml)**
  - Add `mailpit` (`axllent/mailpit:latest`) exposing SMTP on `${MAILPIT_SMTP_PORT:-1025}:1025` and Web UI on `${MAILPIT_UI_PORT:-8025}:8025`.
- **[`src/main/resources/application.properties`](../../src/main/resources/application.properties)** & **[`.env.example`](../../.env.example)**
  - Wire Spring Mail via environment variables (`SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD`, `SPRING_MAIL_SMTP_AUTH`, `SPRING_MAIL_STARTTLS_ENABLE`) defaulting to local Mailpit (`localhost:1025`).
  - Add `vpimon.mail.from=${VPIMON_MAIL_FROM:noreply@vpimon.local}` and `vpimon.mail.base-url=${VPIMON_BASE_URL:http://localhost:8080}`.
  - Extend `AuthProperties` with `verificationTokenHours=24`, `passwordResetTokenMinutes=30`, and `minPasswordLength=12`.

---

### 2. Database Schema & Transactional Incremental Migration (`AGENTS.md` §7)
- **[MODIFY] [`src/main/resources/db/schema-init.sql`](../../src/main/resources/db/schema-init.sql)**
  - Add `user_token` table (PostgreSQL 18 `uuidv7()`, `TEXT`, `TIMESTAMPTZ`, `ON DELETE CASCADE`):
    ```sql
    CREATE TABLE IF NOT EXISTS user_token (
        id UUID PRIMARY KEY DEFAULT uuidv7(),
        user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
        token_type TEXT NOT NULL CHECK (token_type IN ('EMAIL_VERIFICATION', 'PASSWORD_RESET')),
        token_hash TEXT NOT NULL UNIQUE,
        expires_at TIMESTAMPTZ NOT NULL,
        used_at TIMESTAMPTZ,
        created_at TIMESTAMPTZ NOT NULL DEFAULT now()
    );

    CREATE INDEX IF NOT EXISTS idx_user_token_user_type
        ON user_token (user_id, token_type);
    ```
- **[NEW] `src/main/resources/db/migrations/migration_2026-12-15_2.sql`**
  - Transactional (`BEGIN; ... COMMIT;`) incremental migration creating `user_token` for existing databases.

---

### 3. Token Persistence & Email Service (`de.oberamsystems.vpimon.user` & `mail`)
- **[NEW] `user/TokenType.java`** — Enum `EMAIL_VERIFICATION`, `PASSWORD_RESET`.
- **[NEW] `user/UserToken.java`** — Mutable JPA `@Entity` mapped to `user_token` (`@UuidGenerator(style = VERSION_7)`, lazy `@ManyToOne AppUser`, `tokenHash`, `expiresAt`, `usedAt`, `createdAt`).
- **[NEW] `user/UserTokenRepository.java`** — Lookup by `(tokenHash, tokenType)` and active unused tokens by `(userId, tokenType)`.
- **[NEW] `user/TokenGenerator.java`** — 256-bit `SecureRandom` URL-safe Base64 token generation and SHA-256 hex hashing (only hashes are persisted).
- **[NEW] `config/VpimonMailProperties.java`** — `@ConfigurationProperties(prefix = "vpimon.mail")` (`from`, `baseUrl`).
- **[NEW] `mail/EmailService.java` & `mail/SmtpEmailService.java`** — Sends plain-text verification and password-reset emails via `JavaMailSender`.

---

### 4. User Management Service (`de.oberamsystems.vpimon.user`)
- **[NEW] `user/UserManagementException.java`** — Clean user-facing domain exception.
- **[NEW] `user/UserManagementService.java`** (`@Transactional`):
  - `register(email, password, confirmPassword)` — Enforces `registrationEnabled`, email format, minimum 12-character password, and confirmation match; hashes with Argon2; assigns `ROLE_USER`, `emailVerified = false`; sends 24-hour verification link; avoids account enumeration.
  - `verifyEmail(rawToken)` — Validates SHA-256 hash, unused state, and expiry; sets `emailVerified = true` and invalidates token.
  - `resendVerificationEmail(email)` — Enumeration-safe resend for unverified enabled accounts.
  - `requestPasswordReset(email)` — Enumeration-safe 30-minute `PASSWORD_RESET` token issuance & email dispatch.
  - `resetPassword(rawToken, newPassword, confirmPassword)` — Validates token and new password; updates Argon2 hash; marks token used and revokes other open reset tokens.
  - `changePassword(userId, currentPassword, newPassword, confirmPassword)` — Verifies current password via `PasswordEncoder.matches`, updates Argon2 hash.
  - `deleteOwnAccount(userId, currentPassword)` — Verifies current password and deletes `AppUser` (cascading tokens and future salary entries).
  - Admin operations: `listAllUsers()`, `setUserEnabled(targetId, enabled, actingAdminId)`, `changeUserRole(targetId, role, actingAdminId)`, `deleteUserByAdmin(targetId, actingAdminId)` — all enforcing self-lockout protection so an admin cannot disable, demote, or delete themselves.

---

### 5. Security & Web Layer (`de.oberamsystems.vpimon.config` & `web`)
- **[MODIFY] [`config/SecurityConfig.java`](../../src/main/java/de/oberamsystems/vpimon/config/SecurityConfig.java)**
  - Permit publicly: `/register`, `/verify-email`, `/resend-verification`, `/forgot-password`, `/reset-password` (CSRF remains active on all `POST` forms).
  - `/account/**` requires authentication; `/admin/**` requires `ROLE_ADMIN`.
- **[NEW] `web/GlobalModelAttributes.java`** — `@ControllerAdvice` exposing `registrationEnabled` to templates.
- **[NEW] `web/RegistrationController.java`** — `GET/POST /register`, `GET /verify-email`, `GET/POST /resend-verification`.
- **[NEW] `web/PasswordResetController.java`** — `GET/POST /forgot-password`, `GET/POST /reset-password`.
- **[NEW] `web/AccountController.java`** — `GET /account`, `POST /account/password`, `POST /account/delete` (invalidates session & clears `SecurityContext`).
- **[NEW] `web/AdminUserController.java`** — `GET /admin/users`, `POST /admin/users/{id}/toggle-enabled`, `POST /admin/users/{id}/role`, `POST /admin/users/{id}/delete`.

---

### 6. Bootstrap v6 Alpha Templates (`src/main/resources/templates/`)
- All templates follow `AGENTS.md` §9 (prefix grid `md:col-*`/`lg:col-*`, Bootstrap v6 Menus — zero `<select>`, `<dialog class="dialog">` for delete confirmations, `type="module"` for Bootstrap JS, strict CSP with zero inline scripts/styles):
  - **[MODIFY] `fragments/navbar.html`**: Add `Register` (anonymous when `registrationEnabled`), `Account` (authenticated), and `Admin` (`ROLE_ADMIN`).
  - **[MODIFY] `login.html`**: Add links for `Forgot password?`, `Resend verification email`, and `Create an account` (when `registrationEnabled`).
  - **[NEW] `register.html`**, **`verify-email.html`**, **`resend-verification.html`**
  - **[NEW] `forgot-password.html`**, **`reset-password.html`**
  - **[NEW] `account.html`** (change password + `<dialog class="dialog">` account deletion)
  - **[NEW] `admin/users.html`** (user table, Bootstrap v6 Menu role selector, enable/disable toggle, `<dialog class="dialog">` delete confirmation)

---

### 7. Testing & Living Documentation
- **[NEW] `user/UserManagementServiceIT.java`** (extending `AbstractIntegrationTest`, `@MockitoBean EmailService`):
  - Registration, mandatory verification before login, disabled signup flag, password reset (valid, expired, reused), password change, self-delete cascade, and admin operations + self-lockout guards.
- **[NEW] `web/UserManagementWebIT.java`** (extending `AbstractIntegrationTest`, `MockMvc` + `@MockitoBean EmailService`):
  - End-to-end HTTP + CSRF + RBAC flows for `/register`, `/verify-email`, `/forgot-password`, `/reset-password`, `/account`, and `/admin/users` (including zero `<select>` assertion and `403` for `ROLE_USER` on `/admin/users`).
- Update [`CHANGELOG.md`](../../CHANGELOG.md) (`0.0.1`), create `doc/adr/003_user_management_and_tokens.md`, update [`DECISIONS.md`](../../DECISIONS.md), and mark US05 & plan 006 as **Implemented**.

---

## Verification Plan
- Run `./gradlew test` to verify all unit and PostgreSQL 18 Testcontainers integration tests pass cleanly.
