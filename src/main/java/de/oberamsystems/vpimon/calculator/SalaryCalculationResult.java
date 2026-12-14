package de.oberamsystems.vpimon.calculator;

import java.math.BigDecimal;

public record SalaryCalculationResult(
        String countryCode,
        SalaryPeriod salaryPeriod,
        BigDecimal originalSalary,
        BigDecimal adjustedSalary,
        BigDecimal originalAnnualSalary,
        BigDecimal originalMonthlySalary,
        BigDecimal adjustedAnnualSalary,
        BigDecimal adjustedMonthlySalary,
        BigDecimal originalSalaryDm,
        BigDecimal adjustedSalaryDm,
        BigDecimal absoluteDifference,
        BigDecimal cumulativeInflationPct,
        BigDecimal purchasingPowerFactor,
        BigDecimal annualizedInflationPct,
        VpiPoint basePoint,
        VpiPoint targetPoint) {
}
