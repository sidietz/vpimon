# Implementation Plan — Full-History Tariff Table Comparison (VPI Back-Projection)

**Date:** 2026-12-17  
**Status:** Implemented (v0.0.1)

## Problem
When comparing against a normalized **Tariff Table** (`TVöD Bund`, `IG Metall ERA Bayern`, `Besoldungsordnung A Bayern`) on `/compare`, the seeded `tariff_step` rows currently start in `2026`. Because `SalaryComparisonService.evaluateTariffAnnualForYear(...)` returned `null` for all years prior to the earliest `effective_date` (`2026`), only `1` year (`2026`) was included in the comparison chart and cumulative difference calculation.

## Goal
Ensure normalized **Tariff Table** comparisons always span the **entire duration of the user's salary history** (from the earliest saved salary entry through the latest VPI year), restoring full multi-year cumulative differences and complete D3.js comparison curves.

---

## Proposed Changes

1. **[MODIFY] [`SalaryComparisonService.java`](../../src/main/java/de/oberamsystems/vpimon/comparison/SalaryComparisonService.java)**
   - In `buildTariffComparisonReport(...)` / `evaluateTariffAnnualForYear(...)`:
     - For any year `year >= earliestStep.effectiveDate.getYear()`, continue using the exact active published `TariffStep` (`effectiveDate.getYear() <= year`) + `TariffTable` additional compensation.
     - For any earlier year `year < earliestStep.effectiveDate.getYear()` (where no historical tariff round is seeded yet), back-project the earliest published tariff step's total annual compensation using the official German VPI ratio already loaded in `historyReport.yearlyRows()`:
       $$\text{Tariff}_{\text{year}} = \text{Tariff}_{\text{earliest}} \times \frac{\text{VPI}_{\text{year}}}{\text{VPI}_{\text{earliest}}}$$
       (computed with `BigDecimal` / `MathContext.DECIMAL64` and `RoundingMode.HALF_UP`).
     - This ensures every year from the start of the user's salary history has a realistic, inflation-consistent tariff benchmark, and any future addition of historical tariff rounds (e.g., 2020/2022/2024 rows in `tariff-steps.csv`) automatically takes precedence.
2. **[MODIFY] [`TariffComparisonIT.java`](../../src/test/java/de/oberamsystems/vpimon/tariff/TariffComparisonIT.java)**
   - Add a multi-year history test (e.g., user entries starting in `2020` through `2026`) comparing against `DE_IGM_BAYERN` `EG 8` / `Stufe B`, verifying:
     - `comparedYearCount` equals all `7` years (`2020`–`2026`), not `1`.
     - `2026` uses the exact published `58825.00 EUR` total.
     - `2020`–`2025` are populated via VPI back-projection and summed into `cumulativeDeltaAnnual`.
3. **[MODIFY] [`CHANGELOG.md`](../../CHANGELOG.md)**
   - Document the bug fix under `### Fixed` in `## [0.0.1]`.

---

## Verification Plan
- Run `./gradlew test` to verify `TariffComparisonIT` and all existing tests pass.
