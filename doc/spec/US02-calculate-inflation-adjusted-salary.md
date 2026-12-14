# US02: Calculate Inflation-Adjusted Salary

**Status:** Refined — Ready for Implementation  
**Priority:** High (Core Domain)

## User Story
As a **user**, I want to enter an annual or monthly salary amount and a reference year (and optionally a target year) so that I can see what that salary is worth in today's purchasing power (or in any chosen target year) based on the Consumer Price Index—including an informational Deutsche Mark (DM) equivalent for pre-2002 German salaries.

## Context
The inflation-adjusted (equivalent) salary from a base period to a target period is calculated using the ratio of the Consumer Price Index (`2020 = 100`):

$$\text{adjustedSalary} = \text{salary}_{\text{base}} \times \frac{\text{VPI}_{\text{target}}}{\text{VPI}_{\text{base}}}$$

Related derived metrics:
- **Absolute Difference**: $\Delta = \text{adjustedSalary} - \text{salary}_{\text{base}}$
- **Cumulative Inflation (%)**: $\left(\frac{\text{VPI}_{\text{target}}}{\text{VPI}_{\text{base}}} - 1\right) \times 100$
- **Purchasing Power Factor**: $\frac{\text{VPI}_{\text{base}}}{\text{VPI}_{\text{target}}}$ (how much 1 EUR from the target year buys compared to the base year)
- **Annualized Inflation Rate (CAGR, %)**: $\left(\left(\frac{\text{VPI}_{\text{target}}}{\text{VPI}_{\text{base}}}\right)^{\frac{1}{n}} - 1\right) \times 100$ where $n = \text{targetYear} - \text{baseYear}$ (when $n > 0$).
- **Pre-2002 DM Conversion (`DE` only)**: Official fixed rate `1 EUR = 1.95583 DM`.

## Acceptance Criteria
1. **Inputs**:
   - `countryCode` *(optional, defaults to `DE`)*: ISO 3166-1 alpha-2 country code matching [`US01`](US01-load-vpi-data.md).
   - `salary`: positive monetary amount (`BigDecimal`, > 0, up to 2 decimal places) in EUR.
   - `salaryPeriod` *(optional, defaults to `ANNUAL`)*: enum `ANNUAL` or `MONTHLY`, allowing the user to toggle between entering/viewing annual vs. monthly salary.
   - `baseYear`: integer year within the available VPI dataset for `countryCode` (e.g., `1991`–`2026` for `DE`).
   - `baseMonth` *(optional)*: month `1`–`12`. If omitted, the annual average VPI for `baseYear` (across published non-null months) is used.
   - `targetYear` *(optional)*: integer year within the available VPI dataset. Defaults to the latest available year with published data.
   - `targetMonth` *(optional)*: month `1`–`12`. If omitted, the annual average VPI for `targetYear` across all published non-null months (i.e., year-to-date average for an incomplete current year like 2026) is used.
2. **Outputs**:
   - `salaryPeriod` (`ANNUAL` or `MONTHLY`), `originalSalary`, `adjustedSalary` (rounded to 2 decimal places using `RoundingMode.HALF_UP`).
   - Companion period conversion: `originalAnnualSalary` / `originalMonthlySalary` and `adjustedAnnualSalary` / `adjustedMonthlySalary` (factor of `12`) so the UI can cleanly display or toggle between annual and monthly figures.
   - **Pre-2002 DM Equivalents (`DE` only)**:
     - If `countryCode == "DE"` and `baseYear < 2002`, include `originalSalaryDm = originalSalary * 1.95583` (rounded to 2 decimal places, `HALF_UP`).
     - If `countryCode == "DE"` and `targetYear < 2002` (backward calculation), include `adjustedSalaryDm = adjustedSalary * 1.95583` (rounded to 2 decimal places, `HALF_UP`).
     - Otherwise `null` / omitted.
   - `baseVpi`, `targetVpi` (including `baseMonthCount` and `targetMonthCount` so partial years like 2026 with 11/12 months are clearly surfaced).
   - `absoluteDifference`, `cumulativeInflationPct`, `annualizedInflationPct`.
3. **Bi-Directional Support**:
   - Supports forward calculation (`baseYear < targetYear`: "What salary do I need today to match my 2015 salary?").
   - Supports backward calculation (`baseYear > targetYear`: "What would my 2026 salary have been worth in 2005?").
   - Supports same-period calculation (`baseYear == targetYear` and same month → factor `1.0`, 0% inflation).
4. **Validation & Error Handling**:
   - Rejects negative or zero salary with a clear domain validation error.
   - Rejects years/months with no published VPI (`vpi_value IS NULL`, e.g., Dec 2026) or outside the available dataset range, reporting the valid min/max range.
5. **Precision**:
   - All financial, DM conversion, and index calculations use `BigDecimal` (never `double`/`float`) with high intermediate precision (`MathContext.DECIMAL64`).

## Resolved Decisions
1. **Annual / Monthly toggle**: Users can switch between `ANNUAL` and `MONTHLY` salary input/display (default `ANNUAL`, with 12× conversion between periods).
2. **Pre-2002 DM display**: For `DE` calculations where `baseYear < 2002` (or `targetYear < 2002`), display an additional DM value converted using `1 EUR = 1.95583 DM`.
3. **Incomplete current year default**: When no specific `targetMonth` is selected for an incomplete year (e.g., `2026` with Jan–Nov published and Dec `NULL`), use the **year-to-date average** across all published months (`vpi_value IS NOT NULL`), and surface `targetMonthCount` (e.g., `11/12 months`) transparently in the output.

