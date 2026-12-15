# US06: Year-by-Year Salary Progression and Saved History

**Status:** Draft — Pending User Refinement  
**Priority:** Medium

## User Story
As a **user**, I want to see how a salary's required inflation-adjusted value evolves year by year—and optionally compare my actual salary history across multiple years—so that I can understand whether my raises kept pace with German inflation.

## Context
A single two-point comparison (e.g., 2015 vs. 2026) shows the total drift, but seeing the annual progression highlights high-inflation periods (such as 2021–2023) and lets users compare nominal raises against real purchasing power.

## Acceptance Criteria
1. **Single-Salary Annual Trajectory**:
   - Given a base salary and base year, display a year-by-year table from `baseYear` to `targetYear` showing:
     - Year
     - Annual average VPI (`2020 = 100`)
     - Year-over-year inflation (%)
     - Cumulative inflation since `baseYear` (%)
     - Required equivalent salary to maintain `baseYear` purchasing power
2. **Visual Chart**:
   - Display a responsive line/bar chart illustrating the inflation-adjusted salary curve over the selected period (and nominal vs. real salary when comparing multiple entries).
3. **Saved Salary History (Persistence)**:
   - Users can add, edit, and delete personal salary entries (`effectiveDate` as `LocalDate` or `year`/`month`, `amount`, optional `label`/`note`).
   - Persisted in PostgreSQL with UUIDv7 primary keys (`salary_entry` table) and `TIMESTAMPTZ` audit fields (`created_at`, `updated_at`).
   - The history view shows each salary entry's nominal value alongside its inflation-adjusted value in current purchasing power, plus real gain/loss relative to the earliest entry.

## Open Questions for Refinement
- Do you want **both** the automatic single-salary trajectory (stateless) AND persisted multi-year salary history entries, or should we start with only the stateless trajectory?
- For charting, is a lightweight client-side library (e.g., Chart.js or ECharts) preferred, or pure SVG/CSS?
- Should saved salary entries support a CSV export or import?
