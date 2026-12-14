# US03: Interactive Web UI for Salary Inflation Calculator

**Status:** Draft — Pending User Refinement  
**Priority:** High (Core UI)

## User Story
As a **user**, I want a clean, responsive web interface where I can enter my salary and year and immediately see the inflation-adjusted equivalent salary and key inflation metrics without needing technical tools.

## Context
- Rendered with **Spring WebMVC + Thymeleaf** and styled with **Bootstrap v6 Alpha** (`bootstrap@6.0.0-alpha.1`) per [`AGENTS.md`](../../AGENTS.md).
- UI must strictly follow Bootstrap v6 Alpha conventions:
  - Prefix breakpoint grid classes (`md:col-*`, `lg:col-*`).
  - Bootstrap v6 **Menus** (`data-bs-toggle="menu"`, `.menu`, `.menu-item`) paired with hidden inputs for year/month selection — no native `<select>` elements or legacy Bootstrap 5 dropdowns.
  - Responsive navigation using `<dialog class="drawer">` and modals using `<dialog class="dialog">`.
  - Theme color tokens (`.btn-solid.theme-primary`, `.alert.theme-warning`, `.badge.theme-info`).

## Acceptance Criteria
1. **Calculator Form**:
   - Numeric input for salary (in EUR, supporting German or standard decimal input cleanly).
   - Bootstrap v6 Menu selectors for **Base Year** (and optional **Base Month**, defaulting to "Full Year Average").
   - Bootstrap v6 Menu selectors for **Target Year** (defaulting to latest available year) and optional **Target Month**.
   - Clear "Calculate" submit button and "Reset" action.
2. **Result Display**:
   - Prominently displays the **Inflation-Adjusted Salary** alongside the **Original Salary**.
   - Displays summary cards/badges for:
     - Cumulative inflation (%)
     - Purchasing power difference (EUR)
     - Average annual inflation (CAGR %)
     - Exact VPI values used (`baseVpi` → `targetVpi`, base `2020 = 100`)
   - Displays an informational notice if a partial year (e.g., 2026 with 11 of 12 months) was used in the calculation.
3. **Validation & Feedback**:
   - Invalid or missing inputs display inline validation errors without losing the user's entered values.
   - All user-supplied values are safely output-encoded via Thymeleaf (`th:text`).
4. **Responsive Layout**:
   - Usable on both desktop and mobile viewports using Bootstrap v6 prefix grid utilities.

## Open Questions for Refinement
- What UI language should `vpimon` use: **English**, **German**, or **bilingual (i18n)**?
- Should the calculator form submit via standard POST/GET (with bookmarkable query parameters like `/?salary=50000&baseYear=2015&targetYear=2026`) so results can be easily shared or bookmarked?
- Should Bootstrap v6 Alpha assets be served via WebJars/local static files or CDN?
