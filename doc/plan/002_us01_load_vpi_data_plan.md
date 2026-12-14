# Implementation Plan — US01: Load and Persist Historical VPI Data

**User Story:** [`US01-load-vpi-data.md`](../spec/US01-load-vpi-data.md)  
**Date:** 2026-12-14  
**Status:** Proposed — Awaiting Approval

## Goal
Implement the PostgreSQL persistence layer, multi-country VPI schema, German Destatis CSV parser, idempotent startup seeder, and annual aggregation queries for `vpimon` according to [`US01-load-vpi-data.md`](../spec/US01-load-vpi-data.md) and [`AGENTS.md`](../../AGENTS.md).

---

## Proposed Changes

### 1. Build & Configuration
- **[`build.gradle`](../../build.gradle)**
  - Add PostgreSQL JDBC driver: `runtimeOnly 'org.postgresql:postgresql'`.
  - Add Testcontainers PostgreSQL module: `testImplementation 'org.testcontainers:testcontainers-postgresql'`.
- **[`src/main/resources/application.properties`](../../src/main/resources/application.properties)**
  - Configure `spring.jpa.hibernate.ddl-auto=validate` (schema is owned by authoritative baseline SQL).
  - Configure `spring.jpa.properties.hibernate.jdbc.time_zone=${VPIMON_TIMEZONE:Europe/Berlin}`.
  - Configure `vpimon.vpi.seed-resource=classpath:data/vpi.csv`, `vpimon.vpi.default-country-code=DE`, `vpimon.vpi.seed-on-startup=true`.
- **Bundled Seed Data**
  - Copy [`vpi.csv`](../../vpi.csv) to `src/main/resources/data/vpi.csv`.

---

### 2. Authoritative PostgreSQL Baseline Schema
- **[NEW] `src/main/resources/db/schema-init.sql`**
  - Define `vpi_entry` table using native PostgreSQL 18 `uuidv7()`, `TEXT`, and `TIMESTAMPTZ`:
    ```sql
    CREATE TABLE IF NOT EXISTS vpi_entry (
        id UUID PRIMARY KEY DEFAULT uuidv7(),
        country_code TEXT NOT NULL CHECK (country_code ~ '^[A-Z]{2}$'),
        year INTEGER NOT NULL CHECK (year >= 1900 AND year <= 2200),
        month SMALLINT NOT NULL CHECK (month BETWEEN 1 AND 12),
        vpi_value NUMERIC(8, 2),
        mom_change_pct NUMERIC(6, 2),
        updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
        CONSTRAINT uq_vpi_entry_country_year_month UNIQUE (country_code, year, month)
    );

    CREATE INDEX IF NOT EXISTS idx_vpi_entry_country_year
        ON vpi_entry (country_code, year);
    ```

---

### 3. Configuration Beans (`de.oberamsystems.vpimon.config`)
- **[NEW] `TimeZoneConfig.java`**
  - Binds `spring.jpa.properties.hibernate.jdbc.time_zone` and exposes `ZoneId getZoneId()` (no hardcoded timezone literals in business logic).
- **[NEW] `VpiProperties.java`**
  - `@ConfigurationProperties(prefix = "vpimon.vpi")` holding `seedResource` (`Resource`), optional `overrideFile` (`Path`), `defaultCountryCode` (`String`, default `"DE"`), and `seedOnStartup` (`boolean`, default `true`).

---

### 4. Domain Model & Repository (`de.oberamsystems.vpimon.vpi`)
- **[NEW] `VpiEntry.java`**
  - Mutable JPA `@Entity` mapped to `vpi_entry` (Lombok `@Getter`, `@Setter`, `@NoArgsConstructor` — not a Java `record`).
  - Primary key: `@Id @GeneratedValue @UuidGenerator(style = UuidGenerator.Style.VERSION_7)`.
  - Fields:
    - `countryCode` (`@Column(name = "country_code", columnDefinition = "TEXT", nullable = false)`)
    - `year` (`@Column(name = "year", nullable = false)`)
    - `month` (`@Column(name = "month", nullable = false)`)
    - `vpiValue` (`@Column(name = "vpi_value", precision = 8, scale = 2)`, nullable for `...` placeholder rows)
    - `momChangePct` (`@Column(name = "mom_change_pct", precision = 6, scale = 2)`, nullable)
    - `updatedAt` (`@Column(name = "updated_at", nullable = false)`, `OffsetDateTime`)
- **[NEW] `AnnualVpiSummary.java`**
  - Read-only DTO record `(String countryCode, int year, BigDecimal averageVpi, long monthCount)` with `boolean isCompleteYear()` (`monthCount == 12`).
- **[NEW] `VpiEntryRepository.java`**
  - Extends `JpaRepository<VpiEntry, UUID>`.
  - Lookup queries:
    - `findByCountryCode(String countryCode)`
    - `findByCountryCodeAndYearAndMonth(String countryCode, int year, short month)`
    - `findByCountryCodeAndYearOrderByMonthAsc(String countryCode, int year)`
    - `findLatestPublishedEntry(String countryCode)` (`WHERE vpiValue IS NOT NULL ORDER BY year DESC, month DESC`)
  - Annual aggregation queries (filtering `WHERE e.vpiValue IS NOT NULL` so `NULL` placeholder rows like Dec 2026 never skew averages):
    - `findAnnualSummary(String countryCode, int year)` → `Optional<AnnualVpiSummary>`
    - `findAnnualSummaries(String countryCode)` → `List<AnnualVpiSummary>` ordered by `year ASC`

---

### 5. CSV Parser, Upsert Service & Startup Seeder (`de.oberamsystems.vpimon.vpi`)
- **[NEW] `VpiCsvRow.java`**
  - Value record `(int year, short month, BigDecimal vpiValue, BigDecimal momChangePct)`.
- **[NEW] `VpiCsvParseException.java`**
  - Domain runtime exception for malformed CSV input.
- **[NEW] `VpiCsvParser.java`**
  - Parses UTF-8 CSV with header `year,month,vpi,bym` and RFC-4180 quoted fields (supporting German decimal commas like `"60,5"`, `"-0,1"`).
  - Maps German month names (`Januar`–`Dezember`, including `März`) to `1`–`12`.
  - Applies locked-in Destatis marker rules:
    - `vpi`: `"..."` → `null` (placeholder row persisted); numeric string → `BigDecimal`.
    - `bym`: `"."` or `"..."` → `null`; `"-"` → `BigDecimal("0.0")`; numeric string → `BigDecimal`.
- **[NEW] `VpiImportResult.java`**
  - Record `(String countryCode, int inserted, int updated, int unchanged, int totalProcessed)`.
- **[NEW] `VpiImportService.java`**
  - `@Transactional` `importCsv(InputStream inputStream, String countryCode)`:
    - Validates `countryCode` matches `^[A-Z]{2}$`.
    - Parses rows via `VpiCsvParser`.
    - Loads existing entries for `countryCode` into a map keyed by `(year, month)`.
    - Performs idempotent upsert: inserts new rows, updates existing rows only when `vpiValue` or `momChangePct` changed (`compareTo != 0`), stamps `updatedAt = OffsetDateTime.now(timeZoneConfig.getZoneId())`, and returns `VpiImportResult`.
- **[NEW] `VpiDataSeeder.java`**
  - `ApplicationRunner` that executes on startup when `vpimon.vpi.seed-on-startup=true`.
  - Reads `overrideFile` if configured, otherwise `seedResource` (`classpath:data/vpi.csv`), and calls `VpiImportService.importCsv(...)`.

---

### 6. Testing & Verification (`src/test/java/de/oberamsystems/vpimon/`)
- **[NEW] `AbstractIntegrationTest.java`**
  - Static singleton `PostgreSQLContainer("postgres:18-alpine")` annotated with `@ServiceConnection` and `.withInitScript("db/schema-init.sql")` (per `AGENTS.md` §8).
- **[MODIFY] `TestcontainersConfiguration.java` & `VpimonApplicationTests.java`**
  - Wire PostgreSQL Testcontainer so `contextLoads()` passes cleanly against PostgreSQL 18.
- **[NEW] `vpi/VpiCsvParserTest.java`** (Unit Tests)
  - Verifies German month parsing (`März`, `Dezember`), quoted decimal commas, negative numbers, Destatis markers (`.`, `-`, `...`), and malformed CSV error handling.
- **[NEW] `vpi/VpiImportServiceIT.java`** (Integration Tests extending `AbstractIntegrationTest`)
  - Verifies startup seed loads all **432** rows for `DE` (1991–2026).
  - Verifies `2026-12` placeholder row is persisted with `vpi_value = NULL` and `mom_change_pct = NULL`.
  - Verifies `1991-01` has `vpi_value = 60.50` and `mom_change_pct = NULL`; `1991-03` has `mom_change_pct = 0.00`.
  - Verifies idempotency: re-importing `vpi.csv` yields `inserted = 0`, `updated = 0`, `unchanged = 432`, total rows still `432`.
  - Verifies updating a placeholder row (e.g., providing a value for `2026-12`) updates the existing row in place without duplicating.
  - Verifies multi-country uniqueness: importing a second country code (e.g., `AT`) for overlapping `(year, month)` succeeds independently.
  - Verifies annual aggregation: `2026` returns `monthCount = 11` and an accurate `averageVpi` excluding Dec 2026's `NULL`; `2020` returns `monthCount = 12` and `averageVpi ≈ 100.00`.

### 7. Living Documentation (Post-Implementation)
- Create [`CHANGELOG.md`](../../CHANGELOG.md) under `## [0.0.1] - 2026-12-14` documenting the US01 additions.
- Create [`doc/adr/001_vpi_data_model_and_ingestion.md`](../adr/001_vpi_data_model_and_ingestion.md) and [`DECISIONS.md`](../../DECISIONS.md) capturing the multi-country schema, UUIDv7, `NULL` placeholder, and baseline SQL decisions.

---

## Verification Plan
1. Run `./gradlew test` to execute all unit tests (`VpiCsvParserTest`) and Testcontainers PostgreSQL 18 integration tests (`VpimonApplicationTests`, `VpiImportServiceIT`).
2. Confirm zero schema validation warnings/errors from Hibernate (`ddl-auto=validate`).
