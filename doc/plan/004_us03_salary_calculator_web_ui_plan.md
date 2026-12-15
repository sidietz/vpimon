# Implementation Plan — US03: Interactive Web UI for Salary Inflation Calculator

**User Story:** [`US03-salary-calculator-web-ui.md`](../spec/US03-salary-calculator-web-ui.md)  
**Date:** 2026-12-14  
**Status:** Implemented (v0.0.1)

## Goal
Build a responsive, English-language Thymeleaf + **Bootstrap v6 Alpha** (`bootstrap@6.0.0-alpha.1` via WebJars) web interface for `vpimon` that submits via bookmarkable `GET` query parameters, integrates [`InflationCalculatorService`](../../src/main/java/de/oberamsystems/vpimon/calculator/InflationCalculatorService.java), and strictly adheres to [`AGENTS.md`](../../AGENTS.md) §9–10.

---

## Proposed Changes

### 1. Build Dependencies (`build.gradle`)
- Add Bootstrap v6 Alpha and WebJars versionless locator:
  - `implementation 'org.webjars.npm:bootstrap:6.0.0-alpha.1'`
  - `implementation 'org.webjars:webjars-locator-lite:1.1.5'`

---

### 2. Security Baseline (`de.oberamsystems.vpimon.config`)
- **[NEW] `SecurityConfig.java`**
  - Configures `SecurityFilterChain` to permit all currently used routes publicly (`GET /`, `/webjars/**`, `/css/**`, `/js/**`, `/favicon.ico`, `/error`, and `anyRequest().permitAll()`) for the time being until user accounts and RBAC are implemented in [`US04`](../spec/US04-authentication-and-security.md) / [`US05`](../spec/US05-user-management.md).
  - Keeps CSRF protection enabled and standard security headers active (`X-Content-Type-Options`, `X-Frame-Options`).

---

### 3. Web Layer (`de.oberamsystems.vpimon.web`)
- **[NEW] `CalculatorForm.java`**
  - Mutable JavaBean (`@Getter`, `@Setter`, `@NoArgsConstructor`) for Spring MVC `GET` query parameter binding:
    - `String salary` *(parsed explicitly with standard `.` decimal validation for clean user-facing error messages)*
    - `SalaryPeriod salaryPeriod` *(default `ANNUAL`)*
    - `Integer baseYear`
    - `Short baseMonth` *(optional, `null` = full-year average)*
    - `Integer targetYear` *(defaults to latest published year, e.g. `2026`)*
    - `Short targetMonth` *(optional, `null` = full-year / YTD average)*
- **[NEW] `CalculatorController.java`**
  - `GET /`:
    - Populates year options (`latestYear..earliestYear`) and English month options (`January`–`December`) from `InflationCalculatorService.getAvailableRange("DE")`.
    - When calculation parameters are supplied (`salary` present), parses and validates inputs, calls `InflationCalculatorService.calculate(...)`, and adds `result` to the model.
    - Catches `InvalidCalculationRequestException` and `VpiDataUnavailableException`, presenting a clean inline error banner while preserving all entered values (never exposing internal stack traces).

---

### 4. Thymeleaf Templates & Static Assets (`src/main/resources/`)
- **[NEW] `templates/calculator.html`**
  - **Bootstrap v6 Alpha Standards (`AGENTS.md` §9)**:
    - Served via WebJars: `/webjars/bootstrap/dist/css/bootstrap.min.css` and `/webjars/bootstrap/dist/js/bootstrap.bundle.min.js`.
    - Prefix breakpoint grid classes (`md:col-*`, `lg:col-*`) — no legacy `col-md-*`.
    - Responsive navbar using `<dialog class="drawer">` (`data-bs-toggle="drawer"`, `.lg:navbar-expand`).
    - All selectors (Salary Period, Base Year, Base Month, Target Year, Target Month) implemented as **Bootstrap v6 Menus** (`data-bs-toggle="menu"`, `.menu-container`, `.menu`, `.menu-item`) paired with hidden `<input>` fields (optional month inputs start `disabled` when empty so `GET` URLs stay clean and bind `null` cleanly). Zero `<select>` tags and zero legacy Bootstrap 5 dropdown classes.
    - Theme color tokens (`.btn-solid.theme-primary`, `.btn-outline.theme-secondary`, `.alert.theme-warning`, `.alert.theme-danger`, `.badge.theme-info`).
  - **Calculator Form & Results**:
    - `GET` form (`action="/"`) with salary input (standard decimal `.`, EUR), Salary Period menu (`Annual` / `Monthly`), Base/Target Year & Month menus, Calculate button, and Reset link (`href="/"`).
    - Results section displaying:
      - **Original Salary** vs. **Inflation-Adjusted Salary** in the chosen period, plus companion annual/monthly equivalent.
      - **Pre-2002 DM equivalent** (`1 EUR = 1.95583 DM`) whenever `originalSalaryDm` or `adjustedSalaryDm` is present.
      - Summary cards: Cumulative Inflation (%), Purchasing Power Difference (EUR), Annualized Inflation (CAGR %), and exact VPI values (`baseVpi` → `targetVpi`, `2020 = 100`).
      - Informational partial-year notice when `basePoint.partialYear()` or `targetPoint.partialYear()` is true (e.g., `2026` YTD average across `11 of 12` published months).
    - All output encoded safely via `th:text`.
- **[NEW] `static/js/vpimon-menu.js`**
  - Clean event-delegated JS synchronizing Bootstrap v6 `.menu-item` clicks (`data-value`, `data-label`, `data-target-input`, `data-target-label`) with hidden inputs (toggling `disabled` when empty) and button labels — no inline `th:onclick` expressions.
- **[NEW] `static/css/vpimon.css`**
  - Minimal layout refinements (scrollable year menus, clear visual hierarchy for result cards, scoped hero header).

---

### 5. Testing & Verification (`src/test/java/de/oberamsystems/vpimon/web/`)
- **[NEW] `CalculatorControllerIT.java`** (extending `AbstractIntegrationTest`)
  - Verifies `GET /` loads anonymously (`200 OK`), includes Bootstrap v6 Menu markup, contains zero `<select>` elements, and serves `/webjars/bootstrap/dist/css/bootstrap.min.css` (`200 OK`).
  - Verifies `GET /?salary=50000&salaryPeriod=ANNUAL&baseYear=2020&targetYear=2026` renders adjusted salary, cumulative inflation, VPI index values, and the `11 of 12` partial-year notice.
  - Verifies `GET /?salary=3000&salaryPeriod=MONTHLY&baseYear=1995&baseMonth=1&targetYear=2026&targetMonth=11` renders `5,365.06` / `5365.06` EUR and the pre-2002 DM equivalent (`5,867.49` / `5867.49` DM).
  - Verifies invalid inputs (`salary=-100`, `salary=abc`, unpublished `targetYear=2026&targetMonth=12`) return `200 OK` with an inline `.alert.theme-danger` error message and preserved form values.

---

### 6. Living Documentation (Post-Implementation)
- Update [`CHANGELOG.md`](../../CHANGELOG.md) under `## [0.0.1] - 2026-12-14` (`### Added`).
- Mark [`US03-salary-calculator-web-ui.md`](../spec/US03-salary-calculator-web-ui.md) and this plan as **Implemented**.

---

## Verification Plan
1. Run `./gradlew test` to execute all unit and PostgreSQL 18 Testcontainers integration tests (including `CalculatorControllerIT`).
2. Verify `./gradlew bootTestRun` starts cleanly and serves the calculator UI on `http://localhost:8080/`.
