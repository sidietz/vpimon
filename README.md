# vpimon — Personal VPI Salary Monitor

`vpimon` is a Java / Spring Boot / PostgreSQL web application that tracks **German Consumer Price Index (Verbraucherpreisindex / VPI)** data from Destatis (`2020 = 100`, 1991–2026) and helps users evaluate whether their salary kept pace with inflation, track multi-year personal salary history, and benchmark their progression against system-wide pay scales or custom growth profiles.

---

## Features

- **Inflation-Adjusted Salary Calculator (`GET /`)**:
  - Public, bookmarkable calculator comparing salaries across years or specific months (1991–2026, including year-to-date partial years) with exact `BigDecimal` arithmetic.
  - Supports annual/monthly toggling, bi-directional adjustments, CAGR, and pre-2002 German DM equivalents (`1 EUR = 1.95583 DM`).
- **Authentication, Self-Registration & User Management (`/login`, `/register`, `/account`, `/admin/users`)**:
  - Fail-closed Spring Security RBAC (`ROLE_USER`, `ROLE_ADMIN`) with **Argon2** password hashing.
  - Self-registration with mandatory single-use SHA-256 hashed email verification tokens (24h TTL), enumeration-safe password reset (30m TTL), account self-service, and admin user management with self-lockout protection.
- **Personal Salary History & Progression (`/history`)**:
  - Authenticated, user-scoped CRUD for salary milestones (`salary_entry`), year-by-year nominal vs. inflation-adjusted baseline progression, interactive **D3.js** SVG charts (served via WebJars under strict `'self'` CSP), and transactional UTF-8 CSV import/export.
- **Salary Profile Comparison (`/compare`)**:
  - Compare your saved salary history against **one selected profile at a time**:
    - **`SYSTEM_WIDE`** reference tariff schedules provisioned via CSV import on startup (**German A10**, **TVöD E12**, **IG Metall EG8**).
    - **`USER_DEFINED`** custom growth profiles (explicit start year, starting salary, fractional fixed yearly `%` increase such as `2.5%`).
  - Both profile kinds support **additional compensation** (`EXTRA_MONTHS`, `PERCENT_OF_BASE`, `FIXED_ANNUAL_EUR`, `NONE`), defaulting to a 13th month salary (`1.00` extra month), plus unified CSV import/export and interactive D3.js comparison charts.
- **Read-Only REST API & Bearer-Authenticated MCP Server (`/api/v1/...`, `/mcp`)**:
  - Public, strictly read-only `GET /api/v1/vpi` and `GET /api/v1/calculate` endpoints with RFC 9457 `ProblemDetail` error responses.
  - Spring AI MCP Server (`/mcp`, Streamable HTTP) exposing `calculate_inflation_adjusted_salary` and `get_vpi_summary`, protected by stateless `Authorization: Bearer <token>` authentication (`VPIMON_MCP_BEARER_TOKEN`, fail-closed when unset).
- **Internationalization (`de` Default / `en`)**:
  - Cookie-persisted (`VPIMON_LANG`) German/English UI switcher in the navbar, locale-aware currency/percent/month/D3.js formatting, and strict locale-matching decimal separator parsing on web forms (`,` in `de`, `.` in `en`; REST API & CSV remain standard `.`).

---

## Tech Stack

- **Runtime & Framework**: Java 27, Spring Boot 4.2.0, Spring Data JPA, Spring Security, Spring Mail, Spring AI MCP Server
- **Database**: PostgreSQL 18 (native `uuidv7()` primary keys, `TEXT`, `DATE`, `TIMESTAMPTZ`)
- **Frontend**: Thymeleaf, Bootstrap v6 Alpha (`6.0.0-alpha.1` via WebJars), D3.js (`7.9.2` via WebJars) — strict `'self'` CSP, zero CDN dependencies
- **Testing**: JUnit 5, MockMvc, shared singleton **Testcontainers** (`postgres:18-alpine`)

---

## Quick Start

### Prerequisites
- **JDK 27**
- **Docker** & **Docker Compose** (for local PostgreSQL 18, Mailpit, and Testcontainers tests)

### 1. Configure Environment Variables
Copy `.env.example` to `.env` (never commit `.env`) and set strong, unique passwords:

```bash
cp .env.example .env
```

Edit `.env` to replace the placeholder values for `POSTGRES_PASSWORD`, `SPRING_DATASOURCE_PASSWORD`, and (optionally) `VPIMON_ADMIN_PASSWORD`.

### 2. Start PostgreSQL 18 & Mailpit
```bash
docker compose up -d
```
- **PostgreSQL 18** initializes automatically from [`src/main/resources/db/schema-init.sql`](src/main/resources/db/schema-init.sql) on port `5432`.
- **Mailpit** captures outgoing verification and password-reset emails locally:
  - SMTP: `localhost:1025`
  - Web UI: `http://localhost:8025`

### 3. Run the Application
Export the variables from `.env` and start Spring Boot:

```bash
set -a && source .env && set +a
./gradlew bootRun
```

Open `http://localhost:8080` in your browser. On startup, `vpimon` automatically seeds:
- German Destatis VPI data (`src/main/resources/data/vpi.csv`)
- System-wide reference salary profiles (`src/main/resources/data/salary-profiles.csv`)
- Initial `ROLE_ADMIN` account (when `VPIMON_ADMIN_EMAIL` and `VPIMON_ADMIN_PASSWORD` are set)

---

## Configuration Reference

Key properties in [`src/main/resources/application.properties`](src/main/resources/application.properties) (overridable via environment variables):

| Environment Variable | Property | Description |
|---|---|---|
| `SPRING_DATASOURCE_URL` | `spring.datasource.url` | PostgreSQL JDBC URL |
| `SPRING_DATASOURCE_USERNAME` | `spring.datasource.username` | PostgreSQL user |
| `SPRING_DATASOURCE_PASSWORD` | `spring.datasource.password` | PostgreSQL password (required, no default) |
| `VPIMON_TIMEZONE` | `spring.jpa.properties.hibernate.jdbc.time_zone` | Dynamic application timezone (default `Europe/Berlin`) |
| `VPIMON_ADMIN_EMAIL` / `VPIMON_ADMIN_PASSWORD` | `vpimon.auth.admin-*` | Optional initial admin account provisioned on startup |
| `VPIMON_REGISTRATION_ENABLED` | `vpimon.auth.registration-enabled` | Enable/disable self-registration (`true` / `false`) |
| `SPRING_MAIL_HOST` / `SPRING_MAIL_PORT` | `spring.mail.*` | SMTP server (defaults to local Mailpit `localhost:1025`) |
| `VPIMON_MAIL_FROM` / `VPIMON_BASE_URL` | `vpimon.mail.*` | Sender address and base URL for verification/reset links |
| `VPIMON_MCP_BEARER_TOKEN` | `vpimon.mcp.bearer-token` | Bearer token for `/mcp` MCP Server (empty = fail-closed `401`) |
| — | `vpimon.vpi.override-file` | Optional external filesystem path overriding bundled `vpi.csv` |
| — | `vpimon.profiles.override-file` | Optional external filesystem path overriding bundled `salary-profiles.csv` |

---

## Database Schema & Migrations

- **Fresh installations** instantiate directly from the authoritative baseline schema: [`src/main/resources/db/schema-init.sql`](src/main/resources/db/schema-init.sql).
- **Existing databases** apply transactional (`BEGIN; ... COMMIT;`) incremental scripts in [`src/main/resources/db/migrations/`](src/main/resources/db/migrations/):
  - `migration_2026-12-15_1.sql` — `app_user`
  - `migration_2026-12-15_2.sql` — `user_token`
  - `migration_2026-12-15_3.sql` — `salary_entry`
  - `migration_2026-12-15_4.sql` — `salary_profile`, `salary_profile_schedule`, `salary_profile_point`, `salary_profile_formula`

---

## Running Tests

Integration tests use a shared singleton PostgreSQL 18 Testcontainers instance (requires Docker):

```bash
./gradlew test
```

---

## Documentation

- [`CHANGELOG.md`](CHANGELOG.md) — Release history and security notes
- [`DECISIONS.md`](DECISIONS.md) — Index of Architectural Decision Records ([`doc/adr/`](doc/adr/))
- [`doc/spec/`](doc/spec/) — User Story specifications (`US01`–`US10`)
- [`doc/plan/`](doc/plan/) — Implementation plans
- [`AGENTS.md`](AGENTS.md) — Engineering and architecture guidelines
