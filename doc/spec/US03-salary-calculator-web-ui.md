# US03: Interactive Web UI for Salary Inflation Calculator

**Status:** Refined — Ready for Implementation  
**Priority:** High (Core UI)

## User Story
As a **user**, I want a clean, responsive English web interface where I can enter my annual or monthly salary and year and immediately see the inflation-adjusted equivalent salary and key inflation metrics—with bookmarkable URLs and without needing technical tools.

## Context
- Rendered with **Spring WebMVC + Thymeleaf** and styled with **Bootstrap v6 Alpha** (`bootstrap@6.0.0-alpha.1`) served via **WebJars** (no external CDN dependency) per [`AGENTS.md`](../../AGENTS.md).
- UI language is **English** with **standard decimal points** (`.`) for now; full internationalization (German/English & locale-aware formatting) is deferred to [`US08`](US08-i18n.md).
- UI must strictly follow Bootstrap v6 Alpha conventions:
  - Prefix breakpoint grid classes (`md:col-*`, `lg:col-*`).
  - Bootstrap v6 **Menus** (`data-bs-toggle="menu"`, `.menu`, `.menu-item`) paired with hidden inputs for year/month/period selection — no native `<select>` elements or legacy Bootstrap 5 dropdowns.
  - Responsive navigation using `<dialog class="drawer">` and modals using `<dialog class="dialog">`.
  - Theme color tokens (`.btn-solid.theme-primary`, `.alert.theme-warning`, `.badge.theme-info`).

## Acceptance Criteria
1. **Calculator Form (`GET` with Query Parameters)**:
   - Submits via `GET` with bookmarkable/shareable query parameters (e.g., `/?salary=50000&salaryPeriod=ANNUAL&baseYear=2015&targetYear=2026&baseMonth=&targetMonth=`).
   - Numeric input for salary in EUR using standard decimal points (e.g., `50000` or `4166.67`).
   - Toggle / Bootstrap v6 Menu for **Salary Period** (`ANNUAL` / `MONTHLY`, default `ANNUAL`), aligned with [`US02`](US02-calculate-inflation-adjusted-salary.md).
   - Bootstrap v6 Menu selectors for **Base Year** (and optional **Base Month**, defaulting to "Full Year Average").
   - Bootstrap v6 Menu selectors for **Target Year** (defaulting to latest available year) and optional **Target Month** (defaulting to "Year-to-Date / Full Year Average").
   - Clear "Calculate" submit button and "Reset" action.
2. **Result Display**:
   - Prominently displays the **Inflation-Adjusted Salary** alongside the **Original Salary** in the selected period, plus the companion annual/monthly equivalent.
   - For pre-2002 German (`DE`) base or target years, displays the additional **DM equivalent** (`1 EUR = 1.95583 DM`) alongside the EUR figure.
   - Displays summary cards/badges for:
     - Cumulative inflation (%)
     - Purchasing power difference (EUR)
     - Average annual inflation (CAGR %)
     - Exact VPI values used (`baseVpi` → `targetVpi`, base `2020 = 100`)
   - Displays an informational notice if a partial year (e.g., `2026`, year-to-date average across 11/12 published months) was used in the calculation.
3. **Validation & Feedback**:
   - Invalid or missing inputs display inline validation errors without losing the user's entered values.
   - All user-supplied values are safely output-encoded via Thymeleaf (`th:text`).
4. **Assets & Responsive Layout**:
   - Bootstrap v6 Alpha CSS/JS (and any icon/helper assets) are packaged as **WebJars** dependencies in [`build.gradle`](../../build.gradle) (with `webjars-locator-lite` or explicit versioned paths).
   - Usable on both desktop and mobile viewports using Bootstrap v6 prefix grid utilities.

## Resolved Decisions
1. **Language & Number Format**: English UI with standard decimal points (`.`); multi-language and locale-specific formatting moved to [`US08`](US08-i18n.md).
2. **Frontend Assets**: Served via **WebJars** dependencies in Gradle (no CDN).
3. **Form Submission**: `GET` with query parameters for now so calculation results are bookmarkable and shareable.
4. **Feature Sync with US02**: Includes Annual/Monthly period toggle and pre-2002 DM equivalent display.

