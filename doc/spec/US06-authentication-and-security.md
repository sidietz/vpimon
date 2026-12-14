# US06: Authentication, Authorization and Security

**Status:** Draft — Pending User Refinement  
**Priority:** Medium

## User Story
As an **application owner**, I want appropriate authentication, role-based access control, and Spring Security protections configured so that personal salary histories and VPI data imports are protected while the core inflation calculator remains easy to use.

## Context
- `spring-boot-starter-security` and `thymeleaf-extras-springsecurity6` are already configured in [`build.gradle`](../../build.gradle).
- [`AGENTS.md`](../../AGENTS.md) mandates security by design: no hardcoded/default passwords, CSRF protection, RBAC, input validation, output encoding, and generic error pages without leaking internals.

## Acceptance Criteria
1. **Access Control Boundaries**:
   - **Public (anonymous)**: Salary inflation calculator UI (`US03`), single-salary progression view, VPI data browser (`US05` read-only), and static assets.
   - **Authenticated (`ROLE_USER`)**: Saved personal salary history CRUD (`US04`), scoped strictly to the logged-in user (users cannot access other users' salary entries).
   - **Administrator (`ROLE_ADMIN`)**: Uploading/refreshing VPI CSV data (`US05`).
2. **Authentication & Credentials**:
   - Form-based login/logout flow styled with Bootstrap v6 Alpha.
   - Passwords hashed with BCrypt/Argon2; any bootstrap admin credentials must be supplied exclusively via environment variables / `@ConfigurationProperties` (never hardcoded defaults).
3. **Web Security Hardening**:
   - CSRF protection enabled on all state-changing web forms.
   - Security headers configured (e.g., `X-Content-Type-Options`, `X-Frame-Options`, CSP).
   - Custom error pages (`400`, `403`, `404`, `500`) that never expose stack traces or SQL/internal error details.

## Open Questions for Refinement
- Should the basic calculator (`US03`) be **publicly accessible without login**, or should the entire app require authentication (e.g., single-user personal tool behind login)?
- Do you want local database-backed users (with registration or admin-managed users), OAuth2/OIDC (e.g., Keycloak), or simple single-user auth?
- If MCP endpoints (`US07`) are enabled, how should they be secured (e.g., API key / Bearer token, or localhost-only)?
