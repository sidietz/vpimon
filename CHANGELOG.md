# Changelog

All notable changes to `vpimon` will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [0.0.1] - 2026-12-14

### Added
- Authoritative PostgreSQL 18+ baseline schema (`src/main/resources/db/schema-init.sql`) defining `vpi_entry` with native `uuidv7()` primary keys, ISO 3166-1 alpha-2 `country_code` (`TEXT`), `(country_code, year, month)` uniqueness, nullable `vpi_value`/`mom_change_pct`, and `TIMESTAMPTZ` audit timestamps.
- Bundled German Destatis CPI dataset (`src/main/resources/data/vpi.csv`, table `61111-0002`, base `2020 = 100`, 1991–2026) with `@ConfigurationProperties` support (`VpiProperties`) for optional external override paths.
- `TimeZoneConfig` binding dynamic `ZoneId` from `spring.jpa.properties.hibernate.jdbc.time_zone`.
- `VpiEntry` JPA entity, `AnnualVpiSummary` projection record, and `VpiEntryRepository` with `NULL`-safe annual average aggregation and latest-published lookup queries.
- `VpiCsvParser` supporting UTF-8 German month names (`Januar`–`Dezember`, including `März`), quoted German decimal commas, and Destatis markers (`...` → `NULL` placeholder, `.` → `NULL`, `-` → `0.0`).
- `VpiImportService` for transactional idempotent upserts by `(country_code, year, month)` and `VpiDataSeeder` (`ApplicationRunner`) for automatic startup ingestion.
- Shared singleton Testcontainers PostgreSQL 18 `AbstractIntegrationTest`, unit tests (`VpiCsvParserTest`), and integration tests (`VpiImportServiceIT`).
- Environment-driven PostgreSQL datasource configuration (`SPRING_DATASOURCE_*`), `docker-compose.yml` (PostgreSQL 18 pre-initialized with `schema-init.sql`), and `.env.example` template for local `./gradlew bootRun` execution.
- Core inflation-adjusted salary calculation engine (`InflationCalculatorService`, `SalaryPeriod`, `SalaryCalculationRequest`, `SalaryCalculationResult`, `VpiPoint`, `VpiAvailableRange`, and domain exceptions) using exact `BigDecimal` arithmetic (`MathContext.DECIMAL64`), supporting annual/monthly toggling, year-to-date partial-year averages, specific month selection, bi-directional adjustments, CAGR, and pre-2002 German DM equivalents (`1 EUR = 1.95583 DM`), verified by `InflationCalculatorServiceTest` and `InflationCalculatorServiceIT`.
- Interactive English Web UI (`CalculatorController`, `CalculatorForm`, `templates/calculator.html`, `static/js/vpimon-menu.js`, `static/css/vpimon.css`) built with Thymeleaf and Bootstrap v6 Alpha (`org.webjars.npm:bootstrap:6.0.0-alpha.1` + `webjars-locator-lite`), using bookmarkable `GET` query parameters, Bootstrap v6 Menus (no `<select>`), prefix grid breakpoints, `<dialog class="drawer">` navigation, pre-2002 DM badges, and partial-year notices, plus `CalculatorControllerIT`.
- PostgreSQL `app_user` table (`schema-init.sql` + transactional incremental migration `migration_2026-12-15_1.sql`), `AppUser` entity, `UserRole`, `AppUserRepository`, `AuthProperties`, and idempotent `AdminUserSeeder` provisioning an initial `ROLE_ADMIN` account from `VPIMON_ADMIN_EMAIL` / `VPIMON_ADMIN_PASSWORD`.
- Bootstrap v6 Alpha login view (`LoginController`, `templates/login.html`), shared `thymeleaf-extras-springsecurity6` navbar fragment (`templates/fragments/navbar.html`), custom generic error pages (`400`, `403`, `404`, `500`, fallback `error.html`), and integration tests (`AdminUserSeederIT`, `SecurityIntegrationIT`).
- PostgreSQL `user_token` table (`schema-init.sql` + transactional incremental migration `migration_2026-12-15_2.sql`), `UserToken` entity, `TokenType`, `UserTokenRepository`, `TokenGenerator` (256-bit `SecureRandom` + SHA-256 hashing), `VpimonMailProperties`, `EmailService`/`SmtpEmailService` (`spring-boot-starter-mail`), and Mailpit service (`axllent/mailpit`) in `docker-compose.yml`.
- `UserManagementService`, `GlobalModelAttributes`, `RegistrationController`, `PasswordResetController`, `AccountController`, and `AdminUserController` supporting self-registration (with `vpimon.auth.registration-enabled` toggle), mandatory email verification, enumeration-safe password reset, account self-service (password change & self-deletion), and admin user management (`/admin/users`) with self-lockout protection.
- Bootstrap v6 Alpha templates for `/register`, `/verify-email`, `/resend-verification`, `/forgot-password`, `/reset-password`, `/account`, and `/admin/users` (using `<dialog class="dialog">` confirmations and Bootstrap v6 Menus), verified by `UserManagementServiceIT` and `UserManagementWebIT`.
- PostgreSQL `salary_entry` table (`schema-init.sql` + transactional incremental migration `migration_2026-12-15_3.sql`), `SalaryEntry` entity, `SalaryEntryRepository` (strict `user_id` ownership scoping), `SalaryHistoryService` (CRUD & multi-year nominal vs. inflation-adjusted progression report), and `SalaryHistoryCsvService` (UTF-8 CSV export/import with formula-injection neutralization and atomic rollback).
- Authenticated `/history` Web UI (`SalaryHistoryController`, `templates/history.html`, `static/js/vpimon-history-chart.js`) using D3.js (`org.webjars.npm:d3:7.9.2` via WebJars) for responsive SVG progression charts with interactive tooltips, Bootstrap v6 Menus & `<dialog>` confirmations, and CSV import/export, verified by `SalaryHistoryServiceIT` and `SalaryHistoryWebIT`.

### Security
- Enforced Argon2 (`Argon2PasswordEncoder` + `org.bouncycastle:bcprov-jdk18on`) for all password hashing (`VpimonUserDetailsService`, `AdminUserSeeder`), requiring `enabled && email_verified` before login.
- Hardened `SecurityConfig` with fail-closed RBAC (`GET /`, `/login`, `/error/**`, and static WebJar assets public; `/admin/**` restricted to `ROLE_ADMIN`; `anyRequest().authenticated()`), CSRF-protected `POST /logout`, strict `Content-Security-Policy`, `X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`, and disabled error stacktrace/message exposure.
- Enforced SHA-256 at-rest hashing, single-use invalidation, and strict expiration on email verification (24h) and password reset (30m) tokens, enumeration-safe responses on registration/resend/reset flows, and admin self-lockout guards.
- Enforced per-user ownership isolation on `salary_entry` queries, bounded multipart CSV uploads (`1MB`), neutralized CSV formula-injection prefixes on export, and kept D3.js charting 100% compliant with strict `'self'` `Content-Security-Policy` via WebJars and inert `<script type="application/json">` data transfer.
