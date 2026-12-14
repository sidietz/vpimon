# Implementation Plan — US02: Calculate Inflation-Adjusted Salary

**User Story:** [`US02-calculate-inflation-adjusted-salary.md`](../spec/US02-calculate-inflation-adjusted-salary.md)  
**Date:** 2026-12-14  
**Status:** Implemented (v0.0.1)

## Goal
Implement the core inflation-adjusted salary calculation domain service in `de.oberamsystems.vpimon.calculator` using exact `BigDecimal` arithmetic, supporting annual/monthly toggling, year-to-date partial-year averages, specific month selection, bi-directional (forward/backward) adjustments, pre-2002 German DM equivalents (`1 EUR = 1.95583 DM`), and multi-country lookup built on [`US01`](../spec/US01-load-vpi-data.md).

---

## Proposed Changes

### 1. Domain Types (`de.oberamsystems.vpimon.calculator`)
- **[NEW] `SalaryPeriod.java`**
  - Enum: `ANNUAL`, `MONTHLY` (with `BigDecimal MONTHS_PER_YEAR = BigDecimal.valueOf(12)` conversion helpers).
- **[NEW] `SalaryCalculationRequest.java`**
  - Immutable record:
    - `String countryCode` *(optional — defaults to `VpiProperties.getDefaultCountryCode()`, i.e. `"DE"`)*
    - `BigDecimal salary` *(required, `> 0`)*
    - `SalaryPeriod salaryPeriod` *(optional — defaults to `ANNUAL`)*
    - `Integer baseYear` *(required)*
    - `Short baseMonth` *(optional, `1..12`)*
    - `Integer targetYear` *(optional — defaults to latest year with published VPI for `countryCode`)*
    - `Short targetMonth` *(optional, `1..12`)*
- **[NEW] `VpiPoint.java`**
  - Immutable record capturing the exact VPI reference used for base or target:
    - `int year`
    - `Short month` *(`null` when annual / YTD average was used)*
    - `BigDecimal vpiValue` *(exact value used in calculation; helper for 2-decimal display)*
    - `long monthCount` *(`1` for a specific month; `1..12` for annual/YTD average)*
    - `boolean partialYear` *(`true` when `month == null && monthCount < 12`, e.g., `2026` with `11/12` published months)*
- **[NEW] `SalaryCalculationResult.java`**
  - Immutable record containing:
    - `String countryCode`
    - `SalaryPeriod salaryPeriod`
    - `BigDecimal originalSalary` *(scale 2, `HALF_UP`)*
    - `BigDecimal adjustedSalary` *(scale 2, `HALF_UP`)*
    - `BigDecimal originalAnnualSalary`, `BigDecimal originalMonthlySalary`
    - `BigDecimal adjustedAnnualSalary`, `BigDecimal adjustedMonthlySalary`
    - `BigDecimal originalSalaryDm` *(non-null only when `DE` and `baseYear < 2002`)*
    - `BigDecimal adjustedSalaryDm` *(non-null only when `DE` and `targetYear < 2002`)*
    - `BigDecimal absoluteDifference` *(`adjustedSalary - originalSalary`, scale 2)*
    - `BigDecimal cumulativeInflationPct` *(`(targetVpi / baseVpi - 1) * 100`, scale 2)*
    - `BigDecimal purchasingPowerFactor` *(`baseVpi / targetVpi`, scale 4)*
    - `BigDecimal annualizedInflationPct` *(CAGR %, scale 2; `0.00` for identical periods, `null` when span is less than 1 full year to avoid misleading annualized extrapolation)*
    - `VpiPoint basePoint`, `VpiPoint targetPoint`

---

### 2. Domain Exceptions (`de.oberamsystems.vpimon.calculator`)
- **[NEW] `InvalidCalculationRequestException.java`**
  - Thrown for invalid input parameters (null/non-positive salary, invalid `baseMonth`/`targetMonth` outside `1..12`, invalid ISO 3166-1 alpha-2 `countryCode`).
- **[NEW] `VpiDataUnavailableException.java`**
  - Thrown when the requested `(countryCode, year[, month])` has no published VPI data (out-of-range year or `vpi_value IS NULL` placeholder such as `2026-12`).
  - Exposes `countryCode`, `earliestYear`, `latestYear`, and `latestPublishedMonth` so UI (`US03`) and REST/MCP (`US07`) can report the exact valid range.

---

### 3. Calculation Service (`de.oberamsystems.vpimon.calculator`)
- **[NEW] `InflationCalculatorService.java`**
  - `@Service` with `@Transactional(readOnly = true)` depending on `VpiEntryRepository` and `VpiProperties`.
  - Constants:
    - `BigDecimal DM_PER_EUR = new BigDecimal("1.95583")`
    - `int EURO_CASH_YEAR = 2002`
    - `MathContext CALC_PRECISION = MathContext.DECIMAL64`
  - **Resolution Flow**:
    1. Validate `salary > 0`, `countryCode` (`^[A-Z]{2}$`, defaulting to `VpiProperties.getDefaultCountryCode()`), `salaryPeriod` (defaulting to `ANNUAL`), `baseYear != null`, and optional months in `1..12`.
    2. Look up earliest and latest published entries for `countryCode` via `VpiEntryRepository`. If no data exists for `countryCode`, throw `VpiDataUnavailableException`.
    3. Resolve `targetYear` (defaulting to `latestPublished.getYear()` when `null`).
    4. Resolve `basePoint` and `targetPoint`:
       - Specific month → `findByCountryCodeAndYearAndMonth(...)`, requiring `vpiValue != null`.
       - Omitted month → `findAnnualSummary(countryCode, year)` (uses year-to-date average across all non-null published months, e.g., Jan–Nov `2026` with `monthCount = 11`, `partialYear = true`).
    5. Compute `adjustedSalary`, `absoluteDifference`, `cumulativeInflationPct`, `purchasingPowerFactor`, `annualizedInflationPct` (CAGR), companion annual/monthly values, and pre-2002 `DE` DM equivalents.
  - Also expose helper `getAvailableRange(String countryCode)` returning available years/latest published month (directly reusable by [`US03`](../spec/US03-salary-calculator-web-ui.md) dropdown menus).

---

### 4. Testing & Verification (`src/test/java/de/oberamsystems/vpimon/calculator/`)
- **[NEW] `InflationCalculatorServiceTest.java`** (Unit Tests with Mockito)
  - Forward calculation (`baseYear < targetYear`), backward calculation (`baseYear > targetYear`), and same-period calculation (`factor = 1.0`, `0.00%` inflation).
  - Annual vs. Monthly period toggling and 12× companion conversion.
  - Pre-2002 DM conversion for `DE` (`baseYear < 2002` populates `originalSalaryDm`, `targetYear < 2002` populates `adjustedSalaryDm`, non-`DE` leaves DM fields `null`).
  - Validation errors: zero/negative salary, invalid month (`0`, `13`), invalid country code, unpublished `NULL` month, out-of-range year.
- **[NEW] `InflationCalculatorServiceIT.java`** (Integration Tests extending `AbstractIntegrationTest`)
  - Executes against the real seeded 432-row German VPI dataset in PostgreSQL 18:
    - Default target year resolves to `2026` YTD average (`monthCount = 11`, `partialYear = true`).
    - Specific month-to-month calculation (`2020-01` → `2026-11`).
    - Pre-2002 forward (`1995` → `2026`) and backward (`2026` → `1995`) calculations with DM values.
    - Rejecting `2026-12` (`NULL` placeholder) and `1990` (before dataset) with `VpiDataUnavailableException` reporting valid range `1991–2026`.

---

### 5. Living Documentation (Post-Implementation)
- Update [`CHANGELOG.md`](../../CHANGELOG.md) under `## [0.0.1] - 2026-12-14` (`### Added`).
- Mark [`US02-calculate-inflation-adjusted-salary.md`](../spec/US02-calculate-inflation-adjusted-salary.md) and this plan as **Implemented**.

---

## Verification Plan
- Run `./gradlew test` to execute all unit tests (`VpiCsvParserTest`, `InflationCalculatorServiceTest`) and PostgreSQL 18 Testcontainers integration tests (`VpimonApplicationTests`, `VpiImportServiceIT`, `InflationCalculatorServiceIT`).
