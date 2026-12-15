# US04: Authentication, Authorization and Security

**Status:** Implemented  
**Priority:** High

## User Story
As an **application owner**, I want role-based access control, form-based authentication, a provisioned administrator account, and Spring Security protections configured so that the basic salary calculator remains publicly usable without login while advanced features (salary progression, saved salary history, user management, and VPI uploads) are strictly protected.

## Context
- `spring-boot-starter-security` and `thymeleaf-extras-springsecurity6` are already configured in [`build.gradle`](../../build.gradle).
- Shares the PostgreSQL-backed `app_user` model with [`US05`](US05-user-management.md) (self-registration, email verification, password reset, and admin user management).
- [`AGENTS.md`](../../AGENTS.md) mandates security by design: no hardcoded/default passwords, CSRF protection, RBAC, input validation, output encoding, and generic error pages without leaking internals.
- MCP server security is explicitly out of scope here and deferred to [`US08`](US08-rest-api-and-mcp-tools.md).

## Acceptance Criteria
1. **Access Control Boundaries**:
   - **Public (anonymous)**:
     - Basic salary inflation calculator UI (`GET /`, [`US03`](US03-salary-calculator-web-ui.md)).
     - Login page (`/login`), public auth flows from [`US05`](US05-user-management.md) (`/register`, `/verify-email`, `/forgot-password`, `/reset-password`).
     - Static assets (`/webjars/**`, `/css/**`, `/js/**`, `/favicon.ico`) and `/error`.
     - Read-only VPI data browser (when added in [`US07`](US07-browse-and-update-vpi-data.md)).
   - **Authenticated (`ROLE_USER`, `ROLE_ADMIN`)**:
     - Advanced features: salary progression and persisted historical salaries ([`US06`](US06-salary-progression-and-history.md)), scoped strictly to the logged-in user (disabled/hidden for anonymous users).
     - Account self-service (`/account`, [`US05`](US05-user-management.md)).
   - **Administrator (`ROLE_ADMIN`)**:
     - Admin routes (`/admin/**`), including user management ([`US05`](US05-user-management.md)) and VPI CSV upload/refresh ([`US07`](US07-browse-and-update-vpi-data.md)).
   - **Fail-Closed Default**: Any unmapped route requires authentication (`anyRequest().authenticated()`).
2. **Authentication & Default Provisioned Admin**:
   - Database-backed `UserDetailsService` authenticating against `app_user` by email (case-insensitive) and verifying `enabled == true` and `email_verified == true`.
   - Passwords hashed with **Argon2** (using Password4J).
   - Startup seeder provisions a default `ROLE_ADMIN` account (`email_verified = TRUE`, `enabled = TRUE`) using environment-configured `@ConfigurationProperties` (`vpimon.auth.admin-email` / `VPIMON_ADMIN_EMAIL` and `vpimon.auth.admin-password` / `VPIMON_ADMIN_PASSWORD`).
     - Never uses hardcoded default passwords; skips seeding (with a clear log message) if env vars are not supplied, and is idempotent (does not overwrite an existing admin's password on subsequent startups).
   - Form-based login (`/login`) and CSRF-protected POST logout (`/logout`) styled with Bootstrap v6 Alpha, with navbar links reflecting authenticated vs. anonymous state via `thymeleaf-extras-springsecurity6`.
3. **Web Security Hardening**:
   - CSRF protection enabled on all state-changing web forms.
   - Security headers configured (`X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, Content-Security-Policy compatible with WebJars & local static assets).
   - Custom Bootstrap v6 Alpha error pages (`400`, `403`, `404`, `500`) that never expose stack traces, SQL errors, or internal exception details.
4. **Verification**:
   - Integration tests (`*IT.java`) verify anonymous access to `/`, redirect/401/403 enforcement on authenticated & `/admin/**` routes, successful login/logout with the env-provisioned admin account, CSRF rejection on missing tokens, and generic error pages.

## Resolved Decisions
1. **Public vs. Authenticated split**: Basic calculator (`US03`) is publicly accessible without login; advanced features (salary progression & persisted salary history in `US06`, account settings, admin views) require authentication.
2. **Initial account provisioning**: Local PostgreSQL-backed users with a default provisioned `ADMIN` account configured via environment variables (`VPIMON_ADMIN_EMAIL`, `VPIMON_ADMIN_PASSWORD` — no hardcoded defaults).
3. **MCP scope**: Out of scope for `US04`; MCP endpoint security will be designed and implemented in [`US08`](US08-rest-api-and-mcp-tools.md).

