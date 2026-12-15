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
| US04 | Year-by-Year Salary Progression and Saved History | Medium | [`US04-salary-progression-and-history.md`](../spec/US04-salary-progression-and-history.md) |
| US05 | Browse Historical VPI Data and Upload Updated CSV | Medium | [`US05-browse-and-update-vpi-data.md`](../spec/US05-browse-and-update-vpi-data.md) |
| US06 | Authentication, Authorization and Security | Medium | [`US06-authentication-and-security.md`](../spec/US06-authentication-and-security.md) |
| US07 | REST API and MCP Server Integration | Low / Optional | [`US07-rest-api-and-mcp-tools.md`](../spec/US07-rest-api-and-mcp-tools.md) |
| US08 | Internationalization (i18n) and Locale-Aware Formatting | Low / Future | [`US08-i18n.md`](../spec/US08-i18n.md) |
| US09 | User Management, Self-Registration and Password Reset | Medium | [`US09-user-management.md`](../spec/US09-user-management.md) |

## 3. Proposed Phased Implementation Roadmap (Post-Refinement)

1. **Phase 1 — Foundation, Schema & VPI Ingestion (`US01`)**
   - Add PostgreSQL driver & baseline schema (`schema-init.sql` / `tables.sql`) using native `UUIDv7` primary keys, `TEXT`, and `TIMESTAMPTZ`.
   - Set up `AbstractIntegrationTest` with shared singleton Testcontainers PostgreSQL (`@ServiceConnection`).
   - Implement `VpiEntry` JPA entity, `VpiRepository`, German CSV parser (`vpi.csv`), and idempotent startup loader.
2. **Phase 2 — Inflation Calculation Engine (`US02`)**
   - Implement `InflationCalculatorService` using exact `BigDecimal` arithmetic (`MathContext.DECIMAL64`), supporting annual averages, specific months, partial-year detection, forward/backward adjustments, and CAGR.
   - Unit and integration tests covering historical reference calculations and edge cases.
3. **Phase 3 — Web UI & Security Baseline (`US03`, `US06`)**
   - Configure Spring Security (CSRF, security headers, route permissions, custom error pages).
   - Build Thymeleaf layout and calculator view using Bootstrap v6 Alpha (`md:col-*`, Menus replacing `<select>`, `<dialog class="drawer">`, theme tokens).
4. **Phase 4 — Progression Timeline, Saved History & VPI Explorer (`US04`, `US05`)**
   - Add year-by-year trajectory table and visualization.
   - Add optional persisted `salary_entry` CRUD for authenticated users.
   - Add VPI data browser and transactional CSV upload endpoint.
5. **Phase 5 — REST API & MCP Server (`US07`)**
   - Expose `/api/v1/vpi` and `/api/v1/calculate` endpoints with RFC 9457 `ProblemDetail` error handling.
   - Expose Spring AI MCP tools for inflation calculation and VPI lookup.
6. **Phase 6 — Documentation & Verification**
   - Initialize and update `CHANGELOG.md` and `DECISIONS.md` / `doc/adr/`.
   - Run full Gradle test & integration test suite (`./gradlew test`).

## 4. Next Step
Wait for the user to review and refine the user stories in `doc/spec/`, then finalize the implementation plan and begin Phase 1.
