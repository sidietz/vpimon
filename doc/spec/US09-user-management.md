# US09: User Management, Self-Registration and Password Reset

**Status:** Refined — Ready for Implementation  
**Priority:** Medium

## User Story
As a **user**, I want to self-register for a `vpimon` account using my email address and password, verify my email before logging in, reset a forgotten password via email, and manage my account credentials so that I can securely persist and access my personal salary history ([`US04`](US04-salary-progression-and-history.md)). As an **administrator**, I want a basic user management view and a toggle for public signups so that I can govern accounts safely.

## Context
- Works in tandem with [`US06`](US06-authentication-and-security.md) (Spring Security filter chain, login/logout, CSRF, RBAC boundaries).
- Follows [`AGENTS.md`](../../AGENTS.md) standards:
  - PostgreSQL `UUIDv7` primary keys, `TEXT` columns, and `TIMESTAMPTZ` / `OffsetDateTime` timestamps.
  - Bootstrap v6 Alpha UI (Menus for role selection, `<dialog class="dialog">` for destructive confirmations).
  - Security by design: Argon2 password hashing, no hardcoded credentials, environment-driven SMTP settings via `@ConfigurationProperties`, CSRF protection, and no account enumeration.

## Acceptance Criteria
1. **Database Schema & Entities**:
   - `app_user` table in PostgreSQL (`schema-init.sql` + transactional incremental migration):
     - `id UUID PRIMARY KEY DEFAULT uuidv7()`
     - `email TEXT NOT NULL` with a case-insensitive unique index (`CREATE UNIQUE INDEX uq_app_user_email_lower ON app_user (LOWER(email))`)
     - `password_hash TEXT NOT NULL`
     - `role TEXT NOT NULL` (`USER`, `ADMIN`)
     - `email_verified BOOLEAN NOT NULL DEFAULT FALSE`
     - `enabled BOOLEAN NOT NULL DEFAULT TRUE`
     - `created_at TIMESTAMPTZ NOT NULL`, `updated_at TIMESTAMPTZ NOT NULL`
   - `user_token` table for single-use, expiring tokens:
     - `id UUID PRIMARY KEY DEFAULT uuidv7()`
     - `user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE`
     - `token_type TEXT NOT NULL` (`EMAIL_VERIFICATION`, `PASSWORD_RESET`)
     - `token_hash TEXT NOT NULL UNIQUE` (only the SHA-256 hash of the raw token is stored — never plaintext)
     - `expires_at TIMESTAMPTZ NOT NULL`, `used_at TIMESTAMPTZ`, `created_at TIMESTAMPTZ NOT NULL`
2. **Self-Registration (`/register`) & Mandatory Email Verification (`/verify-email`)**:
   - Controlled by `@ConfigurationProperties` flag `vpimon.auth.registration-enabled` (defaults to `true`). When disabled (`false`), the Register link is hidden and `/register` rejects submissions cleanly.
   - Public CSRF-protected registration form accepting `email`, `password`, and `confirmPassword`.
   - Validates email format, password confirmation match, and password strength (minimum 12 characters).
   - Assigns `ROLE_USER` by default and hashes the password with Argon2.
   - Generates a single-use, time-limited email verification token (24-hour expiry) and sends a verification email containing a link to `/verify-email?token=...`.
   - **Verification required before first login**: unverified accounts (`email_verified = FALSE`) are blocked from signing in with a clear prompt and a CSRF-protected option to resend the verification email.
   - Clicking a valid, unexpired verification link marks `email_verified = TRUE` and invalidates the token (`used_at`).
   - Avoids leaking whether an email is already registered during registration/resend.
3. **Password Reset via Email (`/forgot-password` & `/reset-password`)**:
   - Public `/forgot-password` form accepting an email address.
   - Always displays a generic confirmation message (*"If an account exists for that email address, a password reset link has been sent."*) to prevent account enumeration.
   - Generates a cryptographically strong random token (`SecureRandom`, 256-bit), stores its SHA-256 hash with a short expiry (30 minutes), and emails the reset link to `/reset-password?token=...`.
   - Submitting a new password on `/reset-password` validates token validity/expiry/single-use, updates `password_hash`, marks `used_at`, and revokes any other outstanding reset tokens for that user.
4. **Account Self-Service (`/account`)**:
   - Authenticated users can change their password (requiring their current password).
   - Authenticated users can delete their own account via a Bootstrap v6 `<dialog class="dialog">` confirmation prompt (requiring password re-entry), cascading deletion of their saved salary history (`US04`).
5. **Admin User Management (`/admin/users`)**:
   - Restricted strictly to `ROLE_ADMIN`.
   - Lists users with email, role, email verification status, enabled/disabled state, and registration timestamp (`OffsetDateTime`).
   - Supports CSRF-protected admin actions:
     - Enable / disable a user account.
     - Promote / demote role (`USER` ↔ `ADMIN`) via a Bootstrap v6 Menu.
     - Delete a user account (with `<dialog class="dialog">` confirmation).
   - Safeguard: an administrator cannot disable, demote, or delete their own currently signed-in account.
6. **Email Delivery, Bootstrap Admin & Local Mailpit**:
   - Uses `spring-boot-starter-mail` configured exclusively via environment variables / `@ConfigurationProperties` (SMTP host, port, credentials, `from` address, public base URL).
   - Optional bootstrap `ADMIN` account seeded (`email_verified = TRUE`) only when explicit admin email/password environment variables are provided (never default passwords).
   - Add a **Mailpit** container (`axllent/mailpit`) to [`docker-compose.yml`](../../docker-compose.yml) (SMTP port `1025`, Web UI port `8025`) and document the corresponding local SMTP variables in [`.env.example`](../../.env.example).
7. **Verification**:
   - Unit and Testcontainers PostgreSQL 18 integration tests verify registration (enabled & disabled via config flag), mandatory email verification before login, password reset (valid, expired, reused token), password change, account deletion cascade, admin user management & self-lockout guard, and email dispatch.

## Resolved Decisions
1. **Email verification**: Required before first login (`email_verified = TRUE` enforced by `UserDetailsService`), with a resend-verification flow.
2. **Signup toggle**: Controlled by `vpimon.auth.registration-enabled=true` (enabled by default).
3. **Admin UI**: Included at `/admin/users` (`ROLE_ADMIN` only) with enable/disable, role change, delete, and self-lockout protection.
4. **Local email testing**: Mailpit service added to [`docker-compose.yml`](../../docker-compose.yml) for inspecting verification and password-reset emails locally.

