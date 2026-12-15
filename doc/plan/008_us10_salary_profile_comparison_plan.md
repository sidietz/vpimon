# Implementation Plan — US10: Salary Profile Comparison

**User Story:** [`US10-salary-profile-comparasion.md`](../spec/US10-salary-profile-comparasion.md)  
**Date:** 2026-12-15  
**Status:** Implemented (v0.0.1)

## Goal
Add a **Compare** navigation item (placed between **History** and **Account** for authenticated users) leading to `/compare`, where signed-in users can compare their saved salary history ([`US06`](../spec/US06-salary-progression-and-history.md)) against **one selected salary profile at a time** from two scopes:
1. **`SYSTEM_WIDE`** — shared reference tariff schedules visible to all authenticated users (seeded via CSV import with representative defaults for **German A10**, **TVöD E12**, and **IG Metall EG8**, defaulting to a 13th month salary additional compensation).
2. **`USER_DEFINED`** — personal profiles owned by the signed-in user (defined by an explicit start year, starting salary, salary period, fixed yearly percentage increase supporting fractional decimals such as `2.5%`, and optional additional compensation defaulting to a 13th month salary).

All persistence, security, and UI work strictly follows [`AGENTS.md`](../../AGENTS.md) (PostgreSQL 18 `UUIDv7`, `TEXT`, `DATE`, `TIMESTAMPTZ`, `InheritanceType.JOINED`, dual-track schema + transactional migration, Bootstrap v6 Alpha Menus/Dialogs with zero `<select>`, and CSP-safe D3.js via WebJars).

---

## Proposed Changes

### 1. Database Schema & Transactional Migration (`AGENTS.md` §4–7)
- **[MODIFY] [`src/main/resources/db/schema-init.sql`](../../src/main/resources/db/schema-init.sql)**
  - Add normalized tables for the `InheritanceType.JOINED` salary profile hierarchy:
    - `salary_profile` (root):
      - `id UUID PRIMARY KEY DEFAULT uuidv7()`
      - `profile_kind TEXT NOT NULL CHECK (profile_kind IN ('SCHEDULE', 'FORMULA'))`
      - `scope TEXT NOT NULL CHECK (scope IN ('SYSTEM_WIDE', 'USER_DEFINED'))`
      - `user_id UUID REFERENCES app_user(id) ON DELETE CASCADE`
      - `country_code TEXT NOT NULL DEFAULT 'DE' CHECK (country_code ~ '^[A-Z]{2}$')`
      - `code TEXT` (unique non-null slug for idempotent seeding of `SYSTEM_WIDE` profiles, e.g. `DE_A10`, `DE_TVOED_E12`, `DE_IGM_EG8`)
      - `name TEXT NOT NULL`
      - `description TEXT`
      - `additional_compensation_type TEXT NOT NULL DEFAULT 'EXTRA_MONTHS' CHECK (additional_compensation_type IN ('NONE', 'FIXED_ANNUAL_EUR', 'PERCENT_OF_BASE', 'EXTRA_MONTHS'))`
      - `additional_compensation_value NUMERIC(12, 2) NOT NULL DEFAULT 1.00 CHECK (additional_compensation_value >= 0)`
      - `additional_compensation_label TEXT` (e.g., `"13th month salary"`, `"Jahressonderzahlung"`)
      - `created_at TIMESTAMPTZ NOT NULL DEFAULT now()`
      - `updated_at TIMESTAMPTZ NOT NULL DEFAULT now()`
      - Constraint: `CHECK ((scope = 'SYSTEM_WIDE' AND user_id IS NULL) OR (scope = 'USER_DEFINED' AND user_id IS NOT NULL))`
      - Unique partial index on `(code)` where `code IS NOT NULL`, plus index on `(scope, user_id)`.
    - `salary_profile_schedule` (joined subclass for tariff/point-based profiles):
      - `id UUID PRIMARY KEY REFERENCES salary_profile(id) ON DELETE CASCADE`
      - `source_note TEXT` (e.g., pay-table / Erfahrungsstufe reference)
    - `salary_profile_point` (dated salary milestones belonging to a `SCHEDULE` profile):
      - `id UUID PRIMARY KEY DEFAULT uuidv7()`
      - `profile_id UUID NOT NULL REFERENCES salary_profile_schedule(id) ON DELETE CASCADE`
      - `effective_date DATE NOT NULL`
      - `amount NUMERIC(12, 2) NOT NULL CHECK (amount > 0)`
      - `salary_period TEXT NOT NULL CHECK (salary_period IN ('ANNUAL', 'MONTHLY'))`
      - `note TEXT`
      - Unique constraint on `(profile_id, effective_date)`.
    - `salary_profile_formula` (joined subclass for formula-based profiles):
      - `id UUID PRIMARY KEY REFERENCES salary_profile(id) ON DELETE CASCADE`
      - `start_year INTEGER NOT NULL CHECK (start_year >= 1900 AND start_year <= 2200)`
      - `starting_amount NUMERIC(12, 2) NOT NULL CHECK (starting_amount > 0)`
      - `salary_period TEXT NOT NULL CHECK (salary_period IN ('ANNUAL', 'MONTHLY'))`
      - `annual_increase_pct NUMERIC(6, 2) NOT NULL CHECK (annual_increase_pct >= 0 AND annual_increase_pct <= 500)`
- **[NEW] `src/main/resources/db/migrations/migration_2026-12-15_4.sql`**
  - Transactional (`BEGIN; ... COMMIT;`) incremental migration adding the exact same four tables, constraints, and indexes for existing databases.

---

### 2. Unified CSV Import/Export & System-Wide Provisioning
- **[NEW] `src/main/resources/data/salary-profiles.csv`**
  - Bundled UTF-8 dataset defining reasonable representative reference schedules for Germany (`DE`), each defaulting to `additional_compensation_type = EXTRA_MONTHS`, `additional_compensation_value = 1.00`, `additional_compensation_label = "13th month salary"`:
    - `DE_A10` — **German A10 (Bund, Stufe 4)**
    - `DE_TVOED_E12` — **TVöD E12 (Bund/VKA, Stufe 3)**
    - `DE_IGM_EG8` — **IG Metall EG8 (Bayern/BaWü, 35h)**
  - Unified CSV header supporting both `SCHEDULE` and `FORMULA` profiles:
    `profile_code,profile_kind,name,description,source_note,country_code,additional_compensation_type,additional_compensation_value,additional_compensation_label,effective_date,amount,salary_period,note,start_year,starting_amount,annual_increase_pct`
- **[NEW] `de.oberamsystems.vpimon.config.SalaryProfileProperties`** (`@ConfigurationProperties(prefix = "vpimon.profiles")`)
  - Optional external `csvPath` override (defaulting to `classpath:data/salary-profiles.csv`).
- **[NEW] `de.oberamsystems.vpimon.comparison.SalaryProfileCsvService`** (`@Transactional`)
  - `exportProfilesCsv(UUID userId, UUID optionalProfileId)` — exports either a single visible profile (`SYSTEM_WIDE` or owned `USER_DEFINED`) or all of the user's `USER_DEFINED` profiles as UTF-8 RFC-4180 CSV with formula-injection neutralization.
  - `importUserProfilesCsv(UUID userId, InputStream)` — atomic `@Transactional` import validating headers, `profile_kind` (`SCHEDULE`/`FORMULA`), dates (`yyyy-MM-dd`), positive `.` decimals, `salary_period`, `additional_compensation_*`, and fractional `annual_increase_pct` (≤ 2 decimals, `0.00`–`500.00`); always forces `scope = USER_DEFINED` and `user_id = userId` (rolls back completely on any error).
  - `importSystemWideCsv(InputStream)` — atomic `@Transactional` idempotent upsert of `SYSTEM_WIDE` profiles by `profile_code` + `effective_date` (reused by `SalaryProfileSeeder`).
- **[NEW] `de.oberamsystems.vpimon.comparison.SalaryProfileSeeder`** (`ApplicationRunner`, `@Order` after `VpiDataSeeder`)
  - Invokes `SalaryProfileCsvService.importSystemWideCsv(...)` on the configured CSV resource to provision `SYSTEM_WIDE` profiles idempotently on startup.

---

### 3. Domain Model & Comparison Engine (`de.oberamsystems.vpimon.comparison`)
- **[NEW] Enums**:
  - `ProfileScope` (`SYSTEM_WIDE`, `USER_DEFINED`)
  - `AdditionalCompensationType` (`NONE`, `FIXED_ANNUAL_EUR`, `PERCENT_OF_BASE`, `EXTRA_MONTHS`)
- **[NEW] JPA Entities (mutable JavaBeans with Lombok, `AGENTS.md` §6)**:
  - `SalaryProfile` — abstract `@Entity` with `@Inheritance(strategy = InheritanceType.JOINED)` and `@DiscriminatorColumn(name = "profile_kind")`, `@UuidGenerator(style = VERSION_7)`, `scope`, lazy `@ManyToOne AppUser`, `countryCode`, `code`, `name`, `description`, `additionalCompensationType`, `additionalCompensationValue`, `additionalCompensationLabel`, `OffsetDateTime` timestamps.
  - `ScheduleSalaryProfile` — `@DiscriminatorValue("SCHEDULE")`, `sourceNote`, `@OneToMany` ordered `points`.
  - `SalaryProfilePoint` — `@Entity` mapped to `salary_profile_point`.
  - `FormulaSalaryProfile` — `@DiscriminatorValue("FORMULA")`, `startYear`, `startingAmount`, `salaryPeriod`, `annualIncreasePct`.
- **[NEW] Repositories**:
  - `SalaryProfileRepository` — queries for visible profiles (`scope = 'SYSTEM_WIDE' OR user.id = :userId`), strictly owned user profiles (`findByIdAndUserId`), and `findByCode`.
  - `SalaryProfilePointRepository` — `findByProfileIdOrderByEffectiveDateAsc(UUID profileId)`.
- **[NEW] DTOs / Projection Records**:
  - `SalaryProfileSummary` (id, name, scope, profileKind, subtitle/formula summary, additionalCompensationSummary, editable)
  - `YearlyComparisonRow` (year, annualVpi, yoyInflationPct, partialYear, monthCount, userNominalAnnual, userRequiredAnnual, profileAnnual, deltaAnnual, deltaPct, userMilestone)
  - `SalaryComparisonReport` (selectedProfile, availableSystemProfiles, availableUserProfiles, userHasHistory, earliestYear, latestYear, latestMonthCount, latestYearPartial, yearlyRows, latestUserAnnual, latestProfileAnnual, latestDeltaAnnual, latestDeltaPct, cumulativeDeltaAnnual)
- **[NEW] `SalaryComparisonException`** — clean user-facing validation/domain exception.
- **[NEW] `SalaryProfileService`** (`@Transactional`):
  - `listVisibleProfiles(UUID userId)` — returns `SYSTEM_WIDE` profiles and the user's own `USER_DEFINED` profiles.
  - `createUserFormulaProfile(UUID userId, ...)`, `updateUserFormulaProfile(UUID userId, UUID profileId, ...)`, `deleteUserFormulaProfile(UUID userId, UUID profileId)` — validates inputs (non-blank name ≤ 100 chars, valid `startYear` within VPI range, positive `startingAmount` with ≤ 2 decimals, fractional `annualIncreasePct` in `[0.00, 500.00]` with ≤ 2 decimals, valid `additionalCompensation*`) and enforces strict `USER_DEFINED` ownership.
- **[NEW] `SalaryComparisonService`** (`@Transactional(readOnly = true)`):
  - Reuses [`SalaryHistoryService.buildProgressionReport(UUID)`](../../src/main/java/de/oberamsystems/vpimon/history/SalaryHistoryService.java) for the user's yearly nominal & required baseline series.
  - Evaluates the single selected profile (`SYSTEM_WIDE` or owned `USER_DEFINED`) across the user's history years using `BigDecimal` (`MathContext.DECIMAL64`, `RoundingMode.HALF_UP`):
    - **`SCHEDULE`**: active point with latest `effective_date.getYear() <= year` (null before the profile's first effective year).
    - **`FORMULA`**: starting at annualized `startingAmount` in `startYear`, compounds each subsequent year by `1 + (annualIncreasePct / 100)` (null before `startYear`).
    - **Additional Compensation** (applied to both `SCHEDULE` and `FORMULA` annual base values):
      - `NONE`: `+ 0`
      - `FIXED_ANNUAL_EUR`: `+ additionalCompensationValue`
      - `PERCENT_OF_BASE`: `+ baseAnnual * (additionalCompensationValue / 100)`
      - `EXTRA_MONTHS`: `+ (baseAnnual / 12) * additionalCompensationValue`
  - Computes per-year `deltaAnnual = userNominalAnnual - profileAnnual`, `deltaPct`, and `cumulativeDeltaAnnual` over all years where both series are present.

---

### 4. Web Controller, Navigation, D3.js Chart & Bootstrap v6 Alpha UI
- **[MODIFY] [`src/main/resources/templates/fragments/navbar.html`](../../src/main/resources/templates/fragments/navbar.html)**
  - Add `Compare` (`th:href="@{/compare}"`, `activePage == 'compare'`) with `sec:authorize="isAuthenticated()"` placed **between** `History` and `Account`.
- **[NEW] `de.oberamsystems.vpimon.web.ComparisonController`** (`@RequestMapping("/compare")`, protected by `SecurityConfig` `.anyRequest().authenticated()`):
  - `GET /compare` (`@RequestParam(required = false) UUID profileId`) — resolves single selected profile (defaulting to first `SYSTEM_WIDE` profile), builds `SalaryComparisonReport`, serializes chart JSON into inert `<script type="application/json" id="vpimon-compare-chart-data">`, and renders `templates/compare.html`.
  - `POST /compare/profiles` — creates a `USER_DEFINED` formula profile and redirects to `/compare?profileId={newId}`.
  - `POST /compare/profiles/{id}` — updates an owned `USER_DEFINED` profile and redirects to `/compare?profileId={id}`.
  - `POST /compare/profiles/{id}/delete` — deletes an owned `USER_DEFINED` profile and redirects to `/compare`.
  - `GET /compare/profiles/export` (`@RequestParam(required = false) UUID profileId`) — downloads `salary-profiles.csv` (user's `USER_DEFINED` profiles, or a single visible profile).
  - `POST /compare/profiles/import` — CSRF-protected `MultipartFile` CSV upload (≤ `1MB`) importing `USER_DEFINED` profiles atomically and reporting imported count.
- **[NEW] `de.oberamsystems.vpimon.web.UserProfileForm`** — form backing bean for creating/editing `USER_DEFINED` formula profiles (defaulting `annualIncreasePct` to `2.50`, `additionalCompensationType` to `EXTRA_MONTHS`, `additionalCompensationValue` to `1.00`, `additionalCompensationLabel` to `"13th month salary"`).
- **[NEW] `src/main/resources/templates/compare.html`**:
  - Bootstrap v6 Alpha layout (prefix grid `md:col-*`, `lg:col-*`, zero `<select>` elements):
    - **Profile Selector Card**: Bootstrap v6 Menu (`data-bs-toggle="menu"`) with `.menu-header` sections for **System-Wide Profiles** and **My Custom Profiles**, plus button to open `<dialog class="dialog">` for creating a new custom profile (with `<input type="number" step="0.01">` for fractional `%` increases like `2.5`).
    - **Summary KPI Row**: Latest Your Salary, Latest Profile Salary (noting additional compensation), Latest Difference (EUR & %), Cumulative Difference (EUR).
    - **D3.js Comparison Chart Card**: Interactive multi-line SVG chart (`Your Nominal Salary`, `Selected Profile`, and subtle dashed `Inflation-Adjusted Baseline`) with legend and hover/focus tooltip.
    - **My Custom Profiles Card**: Lists user's `USER_DEFINED` profiles with quick Compare, Edit, Delete (`<dialog class="dialog">` confirmation), **Export CSV**, and **Import CSV** (`<dialog class="dialog">` upload) actions.
    - **Year-by-Year Comparison Table**: Year, Annual VPI (YoY %), Your Nominal, Profile Salary, Difference (EUR & %).
    - **Empty History Callout**: If user has no entries in `/history`, displays a friendly prompt with a direct link to `/history`.
- **[NEW] `src/main/resources/static/js/vpimon-compare-chart.js`**:
  - CSP-safe external script using `/webjars/d3/dist/d3.min.js` (same pattern as [`vpimon-history-chart.js`](../../src/main/resources/static/js/vpimon-history-chart.js)) with `ResizeObserver` responsiveness and interactive tooltips.
- **[MODIFY] [`src/main/resources/static/css/vpimon.css`](../../src/main/resources/static/css/vpimon.css)**:
  - Add `.vpimon-line-profile` and `.vpimon-dot-profile` styles for the comparison series.

---

### 5. Testing & Living Documentation
- **[NEW] `src/test/java/de/oberamsystems/vpimon/comparison/SalaryComparisonServiceIT.java`** (extending `AbstractIntegrationTest`):
  - Verify `SalaryProfileSeeder` idempotently seeds `DE_A10`, `DE_TVOED_E12`, `DE_IGM_EG8` via `SalaryProfileCsvService.importSystemWideCsv(...)` with 13th month salary default additional compensation.
  - Verify CSV export/import round-trip (both `SCHEDULE` and `FORMULA` profiles with fractional `%` and additional compensation), formula-injection neutralization, atomic rollback on invalid CSV, and enforcement that user imports can never create `SYSTEM_WIDE` profiles.
  - Verify `USER_DEFINED` profile CRUD, validation errors, and strict ownership isolation (User A cannot view, compare against, edit, or delete User B's custom profile; regular users cannot edit/delete `SYSTEM_WIDE` profiles).
  - Verify comparison math for `SCHEDULE` and `FORMULA` (including fractional `2.5%` compound increase, all four `AdditionalCompensationType` modes, cumulative delta, and partial-year 2026 handling).
  - Verify `ON DELETE CASCADE` deletes `USER_DEFINED` profiles when `AppUser` is deleted.
- **[NEW] `src/test/java/de/oberamsystems/vpimon/web/ComparisonWebIT.java`** (extending `AbstractIntegrationTest`, `MockMvc`):
  - Anonymous `GET /compare` redirects to `/login`.
  - Authenticated `GET /compare` renders navbar with `Compare` positioned between `History` and `Account`, renders zero `<select>` tags, and includes system-wide profiles.
  - Authenticated `POST /compare/profiles` (with `2.5`% increase), edit, delete, `GET /compare/profiles/export`, and `POST /compare/profiles/import` flows with CSRF, plus rejection when attempting to mutate another user's or a system-wide profile.
- **Living Documentation (`AGENTS.md` §1–3)**:
  - Update [`CHANGELOG.md`](../../CHANGELOG.md) under `## [0.0.1]`.
  - Create `doc/adr/005_salary_profile_comparison.md` and link it in [`DECISIONS.md`](../../DECISIONS.md).
  - Mark `doc/spec/US10-salary-profile-comparasion.md` and `doc/plan/008_us10_salary_profile_comparison_plan.md` as **Implemented**.

---

## Verification Plan
- Run `./gradlew test` to verify all existing and new unit & PostgreSQL 18 Testcontainers integration tests pass.
- Verify migration script `migration_2026-12-15_4.sql` syntax and idempotency against the baseline schema.
