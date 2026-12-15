# Implementation Plan — US06: Year-by-Year Salary Progression and Saved History

**User Story:** [`US06-salary-progression-and-history.md`](../spec/US06-salary-progression-and-history.md)  
**Date:** 2026-12-15  
**Status:** Proposed — Awaiting Approval

## Goal
Implement authenticated multi-year personal salary history management (`salary_entry` CRUD), year-by-year nominal vs. inflation-adjusted progression calculations, interactive **D3.js** charting via WebJars, and UTF-8 CSV export/import per [`US06-salary-progression-and-history.md`](../spec/US06-salary-progression-and-history.md) and [`AGENTS.md`](../../AGENTS.md).

---

## Proposed Changes

### 1. Build Dependencies & Configuration
- **[`build.gradle`](../../build.gradle)**
  - Add D3.js WebJar: `implementation 'org.webjars.npm:d3:7.9.2'` (served at `/webjars/d3/dist/d3.min.js` via `webjars-locator-lite`, complying with strict `'self'` CSP).
- **[`src/main/resources/application.properties`](../../src/main/resources/application.properties)**
  - Bound CSV upload size: `spring.servlet.multipart.max-file-size=1MB` and `spring.servlet.multipart.max-request-size=2MB`.

---

### 2. Database Schema & Transactional Incremental Migration (`AGENTS.md` §4–7)
- **[MODIFY] [`src/main/resources/db/schema-init.sql`](../../src/main/resources/db/schema-init.sql)**
  - Add `salary_entry` table (PostgreSQL 18 `uuidv7()`, `ON DELETE CASCADE`, `DATE`, `TEXT`, `TIMESTAMPTZ`):
    ```sql
    CREATE TABLE IF NOT EXISTS salary_entry (
        id UUID PRIMARY KEY DEFAULT uuidv7(),
        user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
        country_code TEXT NOT NULL DEFAULT 'DE' CHECK (country_code ~ '^[A-Z]{2}$'),
        effective_date DATE NOT NULL,
        amount NUMERIC(12, 2) NOT NULL CHECK (amount > 0),
        salary_period TEXT NOT NULL CHECK (salary_period IN ('ANNUAL', 'MONTHLY')),
        label TEXT,
        created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
        updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
    );

    CREATE INDEX IF NOT EXISTS idx_salary_entry_user_date
        ON salary_entry (user_id, effective_date);
    ```
- **[NEW] `src/main/resources/db/migrations/migration_2026-12-15_3.sql`**
  - Transactional (`BEGIN; ... COMMIT;`) incremental migration creating `salary_entry` for existing databases.

---

### 3. Persistence & Progression Domain (`de.oberamsystems.vpimon.history`)
- **[NEW] `SalaryEntry.java`** — Mutable JPA `@Entity` mapped to `salary_entry` (`@UuidGenerator(style = VERSION_7)`, lazy `@ManyToOne AppUser`, `LocalDate effectiveDate`, `BigDecimal amount`, `SalaryPeriod salaryPeriod`, `TEXT` `label`, `OffsetDateTime` audit timestamps).
- **[NEW] `SalaryEntryRepository.java`** — `JpaRepository<SalaryEntry, UUID>` with `findByUserIdOrderByEffectiveDateAscCreatedAtAsc(UUID userId)` and `findByIdAndUserId(UUID id, UUID userId)` (enforcing strict ownership).
- **[NEW] `SalaryEntryView.java`, `YearlyProgressionRow.java`, `SalaryProgressionReport.java`** — Immutable projection records for entry-level real values and year-by-year progression rows (Year, Annual VPI, YoY %, Active Nominal Annual, Required Baseline Annual, Real Surplus/Shortfall EUR & %).
- **[NEW] `SalaryHistoryException.java`** — User-facing validation/domain exception.
- **[NEW] `SalaryHistoryService.java`** (`@Transactional`):
  - Strict user-scoped `createEntry`, `updateEntry`, `deleteEntry` validating positive `BigDecimal` (max 2 decimals), valid `effectiveDate` within published VPI years, and trimmed optional `label` (max 200 chars).
  - `buildProgressionReport(UUID userId)` computing:
    - Earliest entry's normalized annual salary & VPI as the purchasing-power baseline.
    - Year-by-year progression from earliest entry's year through latest published VPI year (handling partial years like `2026` transparently).
    - Each entry's inflation-adjusted equivalent in the latest published VPI period.
- **[NEW] `SalaryHistoryCsvService.java`**:
  - `exportCsv(UUID userId)` — UTF-8 CSV (`effective_date,amount,salary_period,label`) with RFC-4180 escaping and formula-injection neutralization.
  - `importCsv(UUID userId, InputStream)` — Atomic `@Transactional` CSV import validating header, `yyyy-MM-dd` dates, positive `.` decimals, `ANNUAL`/`MONTHLY`, and VPI year bounds; returns count imported or rolls back completely on error.

---

### 4. Web Controller, D3.js Chart & Bootstrap v6 Alpha UI
- **[NEW] `web/SalaryHistoryController.java`** (`@RequestMapping("/history")`, authenticated via `SecurityConfig`):
  - `GET /history` — Renders `history.html` with `SalaryProgressionReport`, add/edit form, and inert `<script type="application/json" id="vpimon-history-chart-data">` payload (strict CSP compliant).
  - `POST /history`, `POST /history/{id}`, `POST /history/{id}/delete` — CSRF-protected CRUD actions.
  - `GET /history/export` — Downloads `salary-history.csv`.
  - `POST /history/import` — Uploads CSV `MultipartFile` and reports imported count.
- **[MODIFY] [`templates/fragments/navbar.html`](../../src/main/resources/templates/fragments/navbar.html)**
  - Add `History` (`/history`) navigation link for authenticated users (`sec:authorize="isAuthenticated()"`).
- **[NEW] `templates/history.html`**
  - Bootstrap v6 Alpha UI: prefix grid (`md:col-*`, `lg:col-*`), Bootstrap v6 Menu for `salaryPeriod` (zero `<select>`), `<dialog class="dialog">` for entry delete confirmation and CSV import upload, D3.js chart container, saved entries table, and year-by-year progression table.
- **[NEW] `static/js/vpimon-history-chart.js`**
  - Uses WebJar `/webjars/d3/dist/d3.min.js` to render a responsive SVG chart comparing **Actual Nominal Salary** vs. **Inflation-Adjusted Required Baseline**, with interactive hover tooltips and `ResizeObserver` responsiveness.
- **[MODIFY] [`static/css/vpimon.css`](../../src/main/resources/static/css/vpimon.css)**
  - Chart container, axis/gridline, and tooltip styles.

---

### 5. Testing & Living Documentation
- **[NEW] `history/SalaryHistoryServiceIT.java`** (extending `AbstractIntegrationTest`):
  - CRUD & cross-user ownership isolation.
  - Multi-year progression math (nominal vs. required baseline, YoY %, partial-year 2026).
  - CSV export/import round-trip, formula-injection neutralization, and transactional rollback on invalid CSV.
  - Cascade deletion when `AppUser` is deleted.
- **[NEW] `web/SalaryHistoryWebIT.java`** (extending `AbstractIntegrationTest`, `MockMvc`):
  - Anonymous redirect to `/login`; authenticated `GET /history`, `POST /history`, `GET /history/export`, `POST /history/import`; `/webjars/d3/dist/d3.min.js` `200 OK`; zero `<select>` tags.
- Update [`CHANGELOG.md`](../../CHANGELOG.md) (`0.0.1`), create `doc/adr/004_salary_history_and_d3_charts.md`, update [`DECISIONS.md`](../../DECISIONS.md), and mark US06 & plan 007 as **Implemented**.

---

## Verification Plan
- Run `./gradlew test` to verify all unit and PostgreSQL 18 Testcontainers integration tests pass.
