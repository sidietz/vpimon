# Initial Plan — vpimon (German VPI Salary Inflation Calculator)

**Status:** Draft — Awaiting User Refinement of [`doc/spec/`](../spec/)  
**Date:** 2026-12-14

## 1. Overview
`vpimon` is a Java 27 / Spring Boot 4.2.0 / PostgreSQL / Thymeleaf (Bootstrap v6 Alpha) web application that calculates inflation-adjusted salaries in Germany using historical Consumer Price Index (*Verbraucherpreisindex*, VPI, `2020 = 100`) data from Destatis ([`vpi.csv`](../../vpi.csv), table `61111-0002`).

## 2. User Story Backlog (`doc/spec/`)

| ID | User Story | Priority | File |
|---|---|---|---|
| US01 | Load and Persist Historical VPI Data | High | [`US01-load-vpi-data.md`](../spec/US01-load-vpi-data.md) |
| US02 | Calculate Inflation-Adjusted Salary | High | [`US02-calculate-inflation-adjusted-salary.md`](../spec/US02-calculate-inflation-adjusted-salary.md) |
| US03 | Interactive Web UI for Salary Inflation Calculator | High | [`US03-salary-calculator-web-ui.md`](../spec/US03-salary-calculator-web-ui.md) |
| US04 | Authentication, Authorization and Security | Medium | [`US04-authentication-and-security.md`](../spec/US04-authentication-and-security.md) |
| US05 | User Management, Self-Registration and Password Reset | Medium | [`US05-user-management.md`](../spec/US05-user-management.md) |
| US06 | Year-by-Year Salary Progression and Saved History | Medium | [`US06-salary-progression-and-history.md`](../spec/US06-salary-progression-and-history.md) |
| US07 | Browse Historical VPI Data and Upload Updated CSV | Medium | [`US07-browse-and-update-vpi-data.md`](../spec/US07-browse-and-update-vpi-data.md) |
| US08 | REST API and MCP Server Integration | Low / Optional | [`US08-rest-api-and-mcp-tools.md`](../spec/US08-rest-api-and-mcp-tools.md) |
| US09 | Internationalization (i18n) and Locale-Aware Formatting | Low / Future | [`US09-i18n.md`](../spec/US09-i18n.md) |

## 3. Proposed Phased Implementation Roadmap (Post-Refinement)

1. **Phase 1 — Foundation, Schema & VPI Ingestion (`US01`)**
   - Add PostgreSQL driver & baseline schema (`schema-init.sql` / `tables.sql`) using native `UUIDv7` primary keys, `TEXT`, and `TIMESTAMPTZ`.
   - Set up `AbstractIntegrationTest` with shared singleton Testcontainers PostgreSQL (`@ServiceConnection`).
   - Implement `VpiEntry` JPA entity, `VpiRepository`, German CSV parser (`vpi.csv`), and idempotent startup loader.
2. **Phase 2 — Inflation Calculation Engine (`US02`)**
   - Implement `InflationCalculatorService` using exact `BigDecimal` arithmetic (`MathContext.DECIMAL64`), supporting annual averages, specific months, partial-year detection, forward/backward adjustments, and CAGR.
   - Unit and integration tests covering historical reference calculations and edge cases.
3. **Phase 3 — Web UI, Authentication & User Management (`US03`, `US04`, `US05`)**
   - Build Thymeleaf layout and calculator view using Bootstrap v6 Alpha (`md:col-*`, Menus replacing `<select>`, `<dialog class="drawer">`, theme tokens).
   - Configure Spring Security (`US04`) and database-backed user management, self-registration, email verification, password reset, and admin user management (`US05`).
4. **Phase 4 — Progression Timeline, Saved History & VPI Explorer (`US06`, `US07`)**
   - Add year-by-year trajectory table and visualization.
   - Add optional persisted `salary_entry` CRUD for authenticated users (`US06`).
   - Add VPI data browser and transactional CSV upload endpoint (`US07`).
5. **Phase 5 — REST API, MCP Server & i18n (`US08`, `US09`)**
   - Expose `/api/v1/vpi` and `/api/v1/calculate` endpoints with RFC 9457 `ProblemDetail` error handling and Spring AI MCP tools (`US08`).
   - Add multi-language (`en`/`de`) and locale-aware formatting (`US09`).
6. **Phase 6 — Documentation & Verification**
   - Initialize and update `CHANGELOG.md` and `DECISIONS.md` / `doc/adr/`.
   - Run full Gradle test & integration test suite (`./gradlew test`).

## 4. Next Step
Wait for the user to review and refine the user stories in `doc/spec/`, then finalize the implementation plan and begin Phase 1.
