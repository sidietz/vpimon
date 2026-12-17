package de.oberamsystems.vpimon.api;

import de.oberamsystems.vpimon.calculator.SalaryCalculationResult;
import de.oberamsystems.vpimon.calculator.SalaryPeriod;
import de.oberamsystems.vpimon.calculator.VpiPoint;
import java.math.BigDecimal;

public record SalaryCalculationApiResponse(
        String countryCode,
        String indexBase,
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
        VpiPointDto baseVpi,
        VpiPointDto targetVpi) {

    public record VpiPointDto(
            int year,
            Integer month,
            BigDecimal vpiValue,
            long monthCount,
            boolean partialYear) {

        static VpiPointDto from(VpiPoint point) {
            return new VpiPointDto(
                    point.year(),
                    point.month() != null ? point.month().intValue() : null,
                    point.displayVpiValue(),
                    point.monthCount(),
                    point.partialYear());
        }
    }

    public static SalaryCalculationApiResponse from(SalaryCalculationResult result) {
        return new SalaryCalculationApiResponse(
                result.countryCode(),
                "2020=100",
                result.salaryPeriod(),
                result.originalSalary(),
                result.adjustedSalary(),
                result.originalAnnualSalary(),
                result.originalMonthlySalary(),
                result.adjustedAnnualSalary(),
                result.adjustedMonthlySalary(),
                result.originalSalaryDm(),
                result.adjustedSalaryDm(),
                result.absoluteDifference(),
                result.cumulativeInflationPct(),
                result.purchasingPowerFactor(),
                result.annualizedInflationPct(),
                VpiPointDto.from(result.basePoint()),
                VpiPointDto.from(result.targetPoint()));
    }
}
