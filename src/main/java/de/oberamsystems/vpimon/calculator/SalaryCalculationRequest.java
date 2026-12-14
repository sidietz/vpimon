package de.oberamsystems.vpimon.calculator;

import java.math.BigDecimal;

public record SalaryCalculationRequest(
        String countryCode,
        BigDecimal salary,
        SalaryPeriod salaryPeriod,
        Integer baseYear,
        Short baseMonth,
        Integer targetYear,
        Short targetMonth) {

    public static SalaryCalculationRequest ofAnnual(BigDecimal salary, int baseYear) {
        return new SalaryCalculationRequest(null, salary, SalaryPeriod.ANNUAL, baseYear, null, null, null);
    }

    public static SalaryCalculationRequest ofAnnual(BigDecimal salary, int baseYear, int targetYear) {
        return new SalaryCalculationRequest(null, salary, SalaryPeriod.ANNUAL, baseYear, null, targetYear, null);
    }
}
