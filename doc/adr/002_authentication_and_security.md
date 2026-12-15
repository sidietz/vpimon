# ADR 002: PostgreSQL-Backed Authentication, Argon2 Hashing, and Fail-Closed RBAC

### Status
Accepted

### Context
`vpimon` keeps its basic German VPI salary calculator publicly accessible without login (`US03`), while advanced features (saved personal salary histories in `US06`, user management in `US05`, and VPI CSV uploads in `US07`) must be protected by role-based access control. `AGENTS.md` §10 mandates Argon2 password hashing, zero hardcoded default passwords, CSRF protection, and generic error handling without leaking internal details.

### Decision
1. **User Persistence (`app_user`)**:
   - Store users in `app_user` with native PostgreSQL 18 `uuidv7()` primary keys, `TEXT` columns, case-insensitive email uniqueness (`UNIQUE INDEX uq_app_user_email_lower ON app_user (LOWER(email))`), `role` (`USER` | `ADMIN`), `email_verified`, `enabled`, and `TIMESTAMPTZ` audit columns.
   - Maintain `schema-init.sql` as the authoritative baseline and ship a transactional incremental migration (`migration_2026-12-15_1.sql` wrapped in `BEGIN; ... COMMIT;`) for existing databases.
2. **Argon2 Password Hashing & Env-Provisioned Admin**:
   - Use Spring Security's `Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8()` backed by `org.bouncycastle:bcprov-jdk18on`.
   - Provision the initial `ROLE_ADMIN` account idempotently via `AdminUserSeeder` only when `VPIMON_ADMIN_EMAIL` and `VPIMON_ADMIN_PASSWORD` are supplied via environment variables (`AuthProperties`); never embed default passwords and never overwrite an existing admin's password on restart.
   - `VpimonUserDetails.isEnabled()` requires both `enabled == true` and `emailVerified == true`, blocking unverified self-registered accounts (`US05`) until email verification completes.
3. **Fail-Closed Web Security & Headers**:
   - Permit `GET /`, `/login`, `/error/**`, and static/WebJar assets publicly; restrict `/admin/**` to `ROLE_ADMIN`; require authentication for all other routes (`anyRequest().authenticated()`).
   - Keep CSRF enabled on all state-changing routes (including `POST /logout`), send `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, and a strict `'self'` `Content-Security-Policy`, and render generic Bootstrap v6 Alpha error pages (`400`, `403`, `404`, `500`) with `server.error.include-stacktrace=never`.
   - Defer MCP server endpoint authentication to `US08`.

### Consequences & Trade-offs
- **Benefits**: Strong memory-hard password storage (Argon2id), zero credential leakage in git/images, clean separation between public calculator and authenticated features, and ready-made `app_user` foundation for `US05` self-registration and password reset.
- **Trade-offs**: Strict `'self'` CSP prohibits inline `<script>` and `style="..."` attributes across all templates (all JS/CSS must live in `/js/**`, `/css/**`, or `/webjars/**`); existing local PostgreSQL volumes require running `migration_2026-12-15_1.sql` once.
