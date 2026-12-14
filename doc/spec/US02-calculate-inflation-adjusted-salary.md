# US02: Calculate Inflation-Adjusted Salary

**Status:** Draft — Pending User Refinement  
**Priority:** High (Core Domain)

## User Story
As a **user**, I want to enter a salary amount and a reference year (and optionally a target year) so that I can see what that salary is worth in today's purchasing power (or in any chosen target year) based on the German Consumer Price Index.

## Context
The inflation-adjusted (equivalent) salary from a base period to a target period is calculated using the ratio of the Consumer Price Index (`2020 = 100`):

$$\text{adjustedSalary} = \text{salary}_{\text{base}} \times \frac{\text{VPI}_{\text{target}}}{\text{VPI}_{\text{base}}}$$

Related derived metrics:
- **Absolute Difference**: $\Delta = \text{adjustedSalary} - \text{salary}_{\text{base}}$
- **Cumulative Inflation (%)**: $\left(\frac{\text{VPI}_{\text{target}}}{\text{VPI}_{\text{base}}} - 1\right) \times 100$
- **Purchasing Power Factor**: $\frac{\text{VPI}_{\text{base}}}{\text{VPI}_{\text{target}}}$ (how much 1 EUR from the target year buys compared to the base year)
- **Annualized Inflation Rate (CAGR, %)**: $\left(\left(\frac{\text{VPI}_{\text{target}}}{\text{VPI}_{\text{base}}}\right)^{\frac{1}{n}} - 1\right) \times 100$ where $n = \text{targetYear} - \text{baseYear}$ (when $n > 0$).

## Acceptance Criteria
1. **Inputs**:
   - `salary`: positive monetary amount (`BigDecimal`, > 0, up to 2 decimal places).
   - `baseYear`: integer year within the available VPI dataset (e.g., `1991`–`2026`).
   - `baseMonth` *(optional)*: month `1`–`12`. If omitted, the annual average VPI for `baseYear` is used.
   - `targetYear` *(optional)*: integer year within the available VPI dataset. Defaults to the latest available year in the database.
   - `targetMonth` *(optional)*: month `1`–`12`. If omitted, the annual average VPI for `targetYear` is used.
2. **Outputs**:
   - `originalSalary`, `adjustedSalary` (rounded to 2 decimal places using `RoundingMode.HALF_UP`).
   - `baseVpi`, `targetVpi` (with indication if either is based on a partial year, e.g., "2026 avg, 11/12 months").
   - `absoluteDifference`, `cumulativeInflationPct`, `annualizedInflationPct`.
3. **Bi-Directional Support**:
   - Supports forward calculation (`baseYear < targetYear`: "What salary do I need today to match my 2015 salary?").
   - Supports backward calculation (`baseYear > targetYear`: "What would my 2026 salary have been worth in 2005?").
   - Supports same-period calculation (`baseYear == targetYear` and same month → factor `1.0`, 0% inflation).
4. **Validation & Error Handling**:
   - Rejects negative or zero salary with a clear domain validation error.
   - Rejects years/months outside the available VPI data range, reporting the valid min/max range.
5. **Precision**:
   - All financial and index calculations use `BigDecimal` (never `double`/`float`) with high intermediate precision (`MathContext.DECIMAL64`).

## Open Questions for Refinement
- For the current incomplete year (e.g., 2026 with Jan–Nov), should the default target use the **year-to-date average** (Jan–Nov 2026) or the **latest single published month** (Nov 2026)?
- Should pre-2002 salaries (before Euro cash introduction in 2002, 1991–2001) be treated as EUR-equivalent amounts, or should an optional DM → EUR conversion (`1 EUR = 1.95583 DM`) be offered?
- Should the user be able to choose between monthly and annual salary display (e.g., toggle gross annual vs. monthly)?
