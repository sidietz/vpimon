# US10: Salary Profile Comparison

**Status:** Ready for Implementation  
**Priority:** Medium

## User Story
As an **authenticated user**, I want a **Compare** navigation button (placed between **History** and **Account**) that lets me compare my saved salary history against a benchmark **salary profile** — either a **system-wide** reference profile (e.g., German A10, TVöD E12, IG Metall EG8) or my own **user-defined** profile (starting salary + fixed yearly percentage increase, including fractional rates such as `2.5%`, plus optional additional compensation) — so that I can evaluate how my actual salary progression performed relative to public pay scales or custom compensation targets.

## Context
- Builds directly on [`US06`](US06-salary-progression-and-history.md) (authenticated user salary history & D3.js progression charts) and [`US04`](US04-authentication-and-security.md) (fail-closed RBAC).
- Restricted to authenticated users (`ROLE_USER`, `ROLE_ADMIN`), with strict ownership isolation for `USER_DEFINED` profiles and shared read visibility for `SYSTEM_WIDE` profiles.
- Follows [`AGENTS.md`](../../AGENTS.md) standards:
  - PostgreSQL 18 `UUIDv7` primary keys, `TEXT` columns, `DATE` (`LocalDate`), `TIMESTAMPTZ` (`OffsetDateTime`), and `InheritanceType.JOINED` for specialized profile types.
  - Authoritative baseline schema (`schema-init.sql`) + transactional incremental migration (`BEGIN; ... COMMIT;`).
  - Bootstrap v6 Alpha UI (Menus replacing `<select>`, `<dialog class="dialog">` for create/edit/delete/import workflows, prefix grid breakpoints).
  - Strict `'self'` Content-Security-Policy with D3.js served via WebJars (`/webjars/d3/dist/d3.min.js`).

## Acceptance Criteria
1. **Navigation Placement**:
   - Authenticated users (`sec:authorize="isAuthenticated()"`) see a **Compare** (`/compare`) navigation link positioned strictly between **History** (`/history`) and **Account** (`/account`) in the navbar.
   - Anonymous users do not see the link and are redirected to `/login` when requesting `/compare`.
2. **Salary Profile Types & Scopes**:
   - **`SYSTEM_WIDE` Profiles** (visible to all authenticated users, read-only on `/compare`):
     - Represent dated tariff/pay-scale schedules (e.g., **German A10**, **TVöD E12**, **IG Metall EG8**) with reasonable representative defaults, provisioned idempotently on startup via the shared CSV import service from bundled reference data (`src/main/resources/data/salary-profiles.csv`).
     - Each schedule point stores `effective_date`, `amount`, `salary_period` (`ANNUAL`/`MONTHLY`), and optional `note`.
   - **`USER_DEFINED` Profiles** (strictly scoped to the owning `user_id` with `ON DELETE CASCADE`):
     - Users can create, edit, and delete their own custom formula profiles on `/compare`.
     - Defined by `name`, explicit `start_year`, explicit `starting_amount`, `salary_period` (`ANNUAL`/`MONTHLY`), and `annual_increase_pct` (`NUMERIC(6, 2)`, supporting fractional percentages such as `2.5%`, range `0.00`–`500.00`).
     - Compounds the annualized starting salary by a fixed yearly increase (`S_t = S_{t-1} * (1 + annual_increase_pct / 100)`) using exact `BigDecimal` arithmetic.
   - **Additional Compensation (both `SYSTEM_WIDE` and `USER_DEFINED`)**:
     - Both profile scopes include an **additional compensation** field on the root `salary_profile` entity to account for annual extras such as *Jahressonderzahlung*, 13th month salary, *Urlaubs-/Weihnachtsgeld*, or annual bonuses:
       - `additional_compensation_type`: `NONE`, `FIXED_ANNUAL_EUR` (flat EUR/year), `PERCENT_OF_BASE` (`%` of annual base), or `EXTRA_MONTHS` (e.g., `1.00` = 13th month salary, `0.80` = 80% *Jahressonderzahlung*).
       - `additional_compensation_value`: non-negative `NUMERIC(12, 2)`.
       - `additional_compensation_label`: optional `TEXT` description (e.g., `"13th month salary"`, `"Jahressonderzahlung"`).
     - Default additional compensation for seeded `SYSTEM_WIDE` profiles and new `USER_DEFINED` profile forms: **`EXTRA_MONTHS` = `1.00`** (`"13th month salary"`).
     - Effective annual profile salary for any year is calculated as `baseAnnual + additionalCompensation` using exact `BigDecimal` arithmetic.
   - Database constraint enforces `(scope = 'SYSTEM_WIDE' AND user_id IS NULL) OR (scope = 'USER_DEFINED' AND user_id IS NOT NULL)`.
3. **Single-Profile Comparison Calculation & Analysis (`/compare`)**:
   - Comparison always runs against **one selected profile at a time**.
   - Users select any visible profile (`SYSTEM_WIDE` or their own `USER_DEFINED` profile) via a Bootstrap v6 **Menu** (`data-bs-toggle="menu"`, zero `<select>` elements), bookmarkable via `?profileId=<uuid>`.
   - Over the user's saved salary history years (earliest entry year through latest published VPI year), compute year by year using exact `BigDecimal` arithmetic:
     - User's active nominal annual salary
     - Selected profile's total annual salary (base + additional compensation) for that year
     - Per-year difference (`User − Profile`) in EUR and `%`
     - Cumulative earnings difference (EUR) across all overlapping years
   - If the user has no salary entries yet, display a clear empty-state callout linking to `/history` while still allowing profile browsing and management.
4. **D3.js Comparison Chart & Table**:
   - Responsive SVG chart rendered via CSP-safe external script (`/js/vpimon-compare-chart.js`) plotting:
     - **Your Nominal Salary**
     - **Selected Profile Salary**
     - **Your Inflation-Adjusted Baseline** (subtle reference curve)
   - Interactive hover/focus tooltips showing exact year, user salary, profile salary, and difference (EUR & `%`).
   - Year-by-year comparison table displaying Year, Annual VPI (YoY `%`), Your Nominal Salary, Profile Salary, and Difference (EUR & `%`).
5. **CSV Import & Export (`SalaryProfileCsvService`)**:
   - Unified UTF-8 CSV format supporting both `SCHEDULE` and `FORMULA` profiles (including `additional_compensation_*` fields), RFC-4180 compliant, standard `.` decimal point, and CSV formula-injection neutralized on export (`=`, `+`, `-`, `@`, `\t`, `\r` prefixed safely).
   - **Startup Provisioning**: `SalaryProfileSeeder` invokes `SalaryProfileCsvService.importSystemWideCsv(...)` to idempotently upsert `SYSTEM_WIDE` profiles (`DE_A10`, `DE_TVOED_E12`, `DE_IGM_EG8`) from `src/main/resources/data/salary-profiles.csv` by `profile_code`.
   - **User Export (`GET /compare/profiles/export`)**: Downloads the user's `USER_DEFINED` profiles (or a single visible profile via `?profileId=<uuid>`, allowing `SYSTEM_WIDE` profiles to be exported as editable templates) as `salary-profiles.csv`.
   - **User Import (`POST /compare/profiles/import`)**: CSRF-protected multipart upload (bounded to `1MB`) that parses and persists imported profiles strictly as `USER_DEFINED` owned by the signed-in user in a single atomic transaction (all-or-nothing rollback on validation errors; regular users can never create or overwrite `SYSTEM_WIDE` profiles).
6. **Security & Verification**:
   - Strict ownership enforcement: users cannot view, compare against, export another user's profile, edit, or delete another user's `USER_DEFINED` profile, nor edit/delete/import `SYSTEM_WIDE` profiles.
   - All mutating forms are CSRF-protected and use `<dialog class="dialog">` for delete confirmations and CSV import upload.
   - PostgreSQL 18 Testcontainers integration tests verify CSV-driven `SYSTEM_WIDE` seeding idempotency, CSV export/import round-trip & malformed-CSV rollback, CSV formula-injection neutralization, ownership isolation, `ON DELETE CASCADE`, comparison math across both profile kinds (including fractional percentages like `2.5%` and additional compensation), navbar placement between `History` and `Account`, and zero `<select>` tags.

## Resolved Decisions
1. **Yearly increase model for `USER_DEFINED` profiles**: Fixed yearly compound increase in `%` supporting fractional decimals (e.g., `2.5%`, up to 2 decimal places).
2. **Starting point for `USER_DEFINED` profiles**: Always explicit `start_year` and `starting_amount` (no implicit "match my earliest salary entry" mode).
3. **Comparison cardinality**: Always compares the user's salary history against **one selected profile at a time**.
4. **System-wide defaults & additional compensation**: Seeded German reference profiles (`German A10`, `TVöD E12`, `IG Metall EG8`) use reasonable representative pay-scale defaults and default additional compensation of **13th month salary** (`EXTRA_MONTHS` = `1.00`, `"13th month salary"`).
5. **System-wide provisioning**: Provisioned idempotently on startup via the shared `SalaryProfileCsvService` from `src/main/resources/data/salary-profiles.csv` (no separate `/admin/profiles` UI required in US10).
