# Implementation Plan — US04: Authentication, Authorization and Security

**User Story:** [`US04-authentication-and-security.md`](../spec/US04-authentication-and-security.md)  
**Date:** 2026-12-15  
**Status:** Implemented (v0.0.1)

## Goal
Implement PostgreSQL-backed authentication, Argon2 password hashing, environment-provisioned admin seeding, fail-closed Spring Security RBAC, security headers, Bootstrap v6 Alpha login/logout UI, and generic custom error pages per [`US04-authentication-and-security.md`](../spec/US04-authentication-and-security.md) and [`AGENTS.md`](../../AGENTS.md) §4–10.

---

## Proposed Changes

### 1. Build Dependencies & Configuration
- **[`build.gradle`](../../build.gradle)**
  - Add Bouncy Castle provider required by Spring Security's `Argon2PasswordEncoder` (`AGENTS.md` §10):
    `implementation 'org.bouncycastle:bcprov-jdk18on:1.80'`
- **[`src/main/resources/application.properties`](../../src/main/resources/application.properties)**
  - Configure auth properties (no hardcoded default passwords):
    ```properties
    vpimon.auth.admin-email=${VPIMON_ADMIN_EMAIL:}
    vpimon.auth.admin-password=${VPIMON_ADMIN_PASSWORD:}
    vpimon.auth.registration-enabled=${VPIMON_REGISTRATION_ENABLED:true}
    ```
  - Harden error responses so internal details are never exposed:
    ```properties
    server.error.include-stacktrace=never
    server.error.include-message=never
    server.error.include-exception=false
    server.error.include-binding-errors=never
    ```
- **[`.env.example`](../../.env.example)**
  - Document `VPIMON_ADMIN_EMAIL` and `VPIMON_ADMIN_PASSWORD` placeholders.

---

### 2. Database Baseline Schema & Transactional Incremental Migration (`AGENTS.md` §7)
- **[MODIFY] [`src/main/resources/db/schema-init.sql`](../../src/main/resources/db/schema-init.sql)**
  - Add `app_user` table (native PostgreSQL 18 `uuidv7()`, `TEXT`, `TIMESTAMPTZ`):
    ```sql
    CREATE TABLE IF NOT EXISTS app_user (
        id UUID PRIMARY KEY DEFAULT uuidv7(),
        email TEXT NOT NULL,
        password_hash TEXT NOT NULL,
        role TEXT NOT NULL CHECK (role IN ('USER', 'ADMIN')),
        email_verified BOOLEAN NOT NULL DEFAULT FALSE,
        enabled BOOLEAN NOT NULL DEFAULT TRUE,
        created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
        updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
    );

    CREATE UNIQUE INDEX IF NOT EXISTS uq_app_user_email_lower
        ON app_user (LOWER(email));
    ```
- **[NEW] `src/main/resources/db/migrations/migration_2026-12-15_1.sql`**
  - Transactional (`BEGIN; ... COMMIT;`) incremental migration creating `app_user` and `uq_app_user_email_lower` for existing/running PostgreSQL instances.

---

### 3. User Persistence & Admin Seeding (`de.oberamsystems.vpimon.user` & `config`)
- **[NEW] `config/AuthProperties.java`**
  - `@ConfigurationProperties(prefix = "vpimon.auth")` holding `adminEmail`, `adminPassword`, and `registrationEnabled`.
- **[NEW] `user/UserRole.java`**
  - Enum `USER`, `ADMIN` with `authority()` returning `"ROLE_USER"` / `"ROLE_ADMIN"`.
- **[NEW] `user/AppUser.java`**
  - Mutable JPA `@Entity` mapped to `app_user` (Lombok `@Getter`, `@Setter`, `@NoArgsConstructor`, `@UuidGenerator(style = UuidGenerator.Style.VERSION_7)`, `@Column(columnDefinition = "TEXT")`, `OffsetDateTime` `createdAt`/`updatedAt`).
- **[NEW] `user/AppUserRepository.java`**
  - `JpaRepository<AppUser, UUID>` with `findByEmailIgnoreCase(String email)` and `existsByEmailIgnoreCase(String email)`.
- **[NEW] `user/AdminUserSeeder.java`** (`ApplicationRunner`)
  - Provisions the default `ROLE_ADMIN` account (`emailVerified = true`, `enabled = true`, Argon2-hashed password) when both `adminEmail` and `adminPassword` are configured via env vars and no account with that email exists yet.
  - Idempotent: never overwrites an existing admin's password on restart, never uses hardcoded default passwords, and never logs plaintext credentials.

---

### 4. Spring Security & Hardening (`de.oberamsystems.vpimon.security` & `config`)
- **[NEW] `security/VpimonUserDetails.java`**
  - `UserDetails` implementation carrying `UUID userId`, `email`, `passwordHash`, `UserRole role`, `emailVerified`, and `enabled`.
  - `isEnabled()` returns `enabled && emailVerified` (blocking unverified or disabled accounts from logging in).
- **[NEW] `security/VpimonUserDetailsService.java`**
  - Loads `AppUser` via `AppUserRepository.findByEmailIgnoreCase(email)` and wraps it in `VpimonUserDetails`.
- **[MODIFY] [`config/SecurityConfig.java`](../../src/main/java/de/oberamsystems/vpimon/config/SecurityConfig.java)**
  - Exposes `PasswordEncoder` bean using `Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8()`.
  - Route rules:
    - Public (`permitAll()`): `GET /`, `/login`, `/error`, `/error/**`, `/webjars/**`, `/css/**`, `/js/**`, `/favicon.ico`.
    - Admin (`hasRole("ADMIN")`): `/admin/**`.
    - Fail-closed default: `anyRequest().authenticated()`.
  - Form login: `.loginPage("/login").usernameParameter("email").defaultSuccessUrl("/", true).permitAll()`.
  - Logout: CSRF-protected `POST /logout` invalidating session and clearing `JSESSIONID`, redirecting to `/?loggedOut`.
  - Security headers: `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, and strict `Content-Security-Policy` (`default-src 'self'; style-src 'self'; script-src 'self'; img-src 'self' data:; font-src 'self'; object-src 'none'; frame-ancestors 'none'; base-uri 'self'; form-action 'self'`).

---

### 5. Bootstrap v6 Alpha Auth & Error UI (`de.oberamsystems.vpimon.web` & `templates/`)
- **[NEW] `web/LoginController.java`**
  - `GET /login` returning `login` view (redirects authenticated users to `/`).
- **[NEW] `templates/fragments/navbar.html`**
  - Shared Bootstrap v6 Alpha navbar + `<dialog class="drawer">` using `thymeleaf-extras-springsecurity6`:
    - Anonymous: shows `Calculator` and `Sign In` (`/login`).
    - Authenticated: shows `Calculator`, signed-in user email, and CSRF-protected `Sign Out` button (`POST /logout`).
- **[MODIFY] [`templates/calculator.html`](../../src/main/resources/templates/calculator.html)**
  - Uses shared `navbar` fragment and displays a subtle confirmation alert when `?loggedOut` is present.
- **[NEW] `templates/login.html`**
  - Bootstrap v6 Alpha login card (`email`, `password`, CSRF token via `th:action="@{/login}"`, generic invalid-credentials `.alert.theme-danger` on `?error`, logout banner on `?loggedOut`).
- **[NEW] `templates/error.html`, `templates/error/400.html`, `403.html`, `404.html`, `500.html`**
  - Clean Bootstrap v6 Alpha generic error pages with zero stack trace or internal error leakage.

---

### 6. Testing & Verification (`src/test/java/de/oberamsystems/vpimon/`)
- **[NEW] `security/AdminUserSeederIT.java`** (extending `AbstractIntegrationTest`)
  - Verifies admin seeding with test `@TestPropertySource` credentials: Argon2 hash (`$argon2id$`), `ROLE_ADMIN`, `emailVerified = true`, and idempotency on re-execution.
- **[NEW] `security/SecurityIntegrationIT.java`** (extending `AbstractIntegrationTest`)
  - Verifies anonymous access to `GET /`, `/login`, and `/webjars/bootstrap/dist/css/bootstrap.min.css`.
  - Verifies fail-closed redirect to `/login` on unmapped protected routes and `/admin/**` when anonymous.
  - Verifies `403 Forbidden` on `/admin/**` for `ROLE_USER`.
  - Verifies form login (`POST /login` with CSRF) succeeds for verified admin, fails for wrong password, and rejects unverified (`email_verified = false`) users.
  - Verifies CSRF protection on `POST /logout` (403 without token, 302 to `/?loggedOut` with token).
  - Verifies security headers (`X-Content-Type-Options`, `X-Frame-Options`, `Content-Security-Policy`) are present.

---

### 7. Living Documentation (Post-Implementation)
- Update [`CHANGELOG.md`](../../CHANGELOG.md) under `## [0.0.1] - 2026-12-14`.
- Create [`doc/adr/002_authentication_and_security.md`](../adr/002_authentication_and_security.md) and link it in [`DECISIONS.md`](../../DECISIONS.md).
- Mark [`US04-authentication-and-security.md`](../spec/US04-authentication-and-security.md) and this plan as **Implemented**.

---

## Verification Plan
- Run `./gradlew test` to execute all unit and PostgreSQL 18 Testcontainers integration tests (`VpiCsvParserTest`, `VpiImportServiceIT`, `InflationCalculatorServiceTest`, `InflationCalculatorServiceIT`, `CalculatorControllerIT`, `AdminUserSeederIT`, `SecurityIntegrationIT`).
