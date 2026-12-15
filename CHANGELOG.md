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
- Interactive English Web UI (`CalculatorController`, `CalculatorForm`, `templates/calculator.html`, `static/js/vpimon-menu.js`, `static/css/vpimon.css`) built with Thymeleaf and Bootstrap v6 Alpha (`org.webjars.npm:bootstrap:6.0.0-alpha.1` + `webjars-locator-lite`), using bookmarkable `GET` query parameters, Bootstrap v6 Menus (no `<select>`), prefix grid breakpoints, `<dialog class="drawer">` navigation, pre-2002 DM badges, and partial-year notices, plus public `SecurityConfig` (until US04/US05 add users/RBAC) and `CalculatorControllerIT`.
