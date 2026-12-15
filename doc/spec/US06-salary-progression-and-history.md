# US06: Year-by-Year Salary Progression and Saved History

**Status:** Refined — Ready for Implementation  
**Priority:** Medium

## User Story
As an **authenticated user**, I want to manage my multi-year personal salary history (including CSV import/export) and visualize my nominal vs. inflation-adjusted purchasing power over time using interactive D3.js charts so that I can see whether my raises kept pace with inflation.

## Context
- Restricted to authenticated users (`ROLE_USER`, `ROLE_ADMIN`) per [`US04`](US04-authentication-and-security.md), with all salary entries strictly scoped to the signed-in user (`user_id` FK referencing `app_user(id) ON DELETE CASCADE`).
- Follows [`AGENTS.md`](../../AGENTS.md) standards:
  - PostgreSQL `UUIDv7` primary keys, `TEXT` columns, `DATE` (`LocalDate`) for `effective_date`, and `TIMESTAMPTZ` (`OffsetDateTime`) for audit timestamps.
  - Authoritative baseline schema (`schema-init.sql`) + transactional incremental migration (`BEGIN; ... COMMIT;`).
  - Bootstrap v6 Alpha UI (Menus replacing `<select>`, `<dialog class="dialog">` for delete confirmations, prefix grid breakpoints).
  - Strict `'self'` Content-Security-Policy: **D3.js** served via WebJars (`org.webjars.npm:d3`), chart script in `/js/**` (zero inline scripts or CDN links).

## Acceptance Criteria
1. **Database Schema & Persistence (`salary_entry`)**:
   - `salary_entry` table in PostgreSQL (`schema-init.sql` + transactional incremental migration):
     - `id UUID PRIMARY KEY DEFAULT uuidv7()`
     - `user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE`
     - `country_code TEXT NOT NULL DEFAULT 'DE' CHECK (country_code ~ '^[A-Z]{2}$')`
     - `effective_date DATE NOT NULL` (mapped to `java.time.LocalDate`)
     - `amount NUMERIC(12, 2) NOT NULL CHECK (amount > 0)`
     - `salary_period TEXT NOT NULL CHECK (salary_period IN ('ANNUAL', 'MONTHLY'))`
     - `label TEXT` (optional employer/role/raise note)
     - `created_at TIMESTAMPTZ NOT NULL`, `updated_at TIMESTAMPTZ NOT NULL`
   - Indexed on `(user_id, effective_date)`.
2. **Salary History CRUD (`/history`)**:
   - Authenticated users can add, edit, and delete their own salary entries (CSRF-protected forms; Bootstrap v6 Menu for `salaryPeriod`; `<dialog class="dialog">` for delete confirmation).
   - Strict ownership enforcement: users cannot view, edit, or delete another user's entries.
   - Normalized comparison basis: all entries are comparable on an annual (or toggled monthly) EUR basis using [`US02`](US02-calculate-inflation-adjusted-salary.md) (`SalaryPeriod` 12× conversion and `InflationCalculatorService`).
3. **Multi-Year Progression Analysis**:
   - Based on the user's saved salary entries (ordered chronologically by `effective_date`), compute:
     - Each entry's **nominal salary** and its **inflation-adjusted equivalent** in the latest published VPI period (e.g., 2026 YTD average).
     - Each entry's **real purchasing power gain/loss** (absolute EUR and %) relative to the user's earliest saved salary entry.
     - A **year-by-year progression table** from the earliest entry's year through the latest published VPI year showing: Year, Annual Avg VPI (`2020 = 100`), YoY Inflation (%), Active Nominal Salary, Required Salary (to maintain earliest-entry purchasing power), and Real Surplus/Shortfall (EUR & %).
4. **D3.js Chart Visualization**:
   - Served via WebJars (`org.webjars.npm:d3`) and rendered in a responsive SVG container using an external script (`/js/vpimon-history-chart.js`, CSP-safe).
   - Plots multi-year curves comparing:
     - **Actual Nominal Salary** progression over time
     - **Inflation-Adjusted ("Real") Required Baseline** from the earliest salary entry
     - Interactive hover/focus tooltips showing exact year, nominal salary, required salary, and real delta.
5. **CSV Import & Export**:
   - **Export (`GET /history/export`)**: Downloads the authenticated user's saved salary entries as `salary-history.csv` (`effective_date,amount,salary_period,label`, UTF-8, standard `.` decimal point, CSV formula-injection safe).
   - **Import (`POST /history/import`)**: CSRF-protected file upload accepting the same CSV format (`effective_date,amount,salary_period,label`), validating file size, headers, dates (`yyyy-MM-dd`), positive amounts, and `ANNUAL`/`MONTHLY` period; persists all rows atomically in a transaction and reports imported count (or clean validation error without partial writes).
6. **Verification**:
   - Unit and Testcontainers PostgreSQL 18 integration tests verify ownership isolation (user A cannot access/delete user B's entries), multi-year progression math, CSV export/import round-trip & malformed CSV rejection, D3 WebJar asset delivery, and Bootstrap v6 UI compliance (zero `<select>` tags).

## Resolved Decisions
1. **Progression model**: Multi-year salary history built directly from the user's persisted `salary_entry` records (authenticated-only per [`US04`](US04-authentication-and-security.md)).
2. **Charting library**: **D3.js** served via WebJars (matching strict `'self'` CSP, no CDN).
3. **CSV Import/Export**: Both export (`GET /history/export`) and transactional import (`POST /history/import`) included.

