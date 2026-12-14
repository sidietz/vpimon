package de.oberamsystems.vpimon.calculator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.oberamsystems.vpimon.AbstractIntegrationTest;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class InflationCalculatorServiceIT extends AbstractIntegrationTest {

    @Autowired
    private InflationCalculatorService calculatorService;

    @Test
    void availableRangeReflectsSeededGermanDatasetExcludingNullDec2026() {
        VpiAvailableRange range = calculatorService.getAvailableRange("DE");

        assertThat(range.countryCode()).isEqualTo("DE");
        assertThat(range.earliestYear()).isEqualTo(1991);
        assertThat(range.earliestMonth()).isEqualTo((short) 1);
        assertThat(range.latestYear()).isEqualTo(2026);
        assertThat(range.latestMonth()).isEqualTo((short) 11);
    }

    @Test
    void calculatesAgainstSeeded2026YearToDateAverage() {
        SalaryCalculationResult result = calculatorService.calculate(
                SalaryCalculationRequest.ofAnnual(new BigDecimal("50000"), 2020));

        assertThat(result.basePoint().year()).isEqualTo(2020);
        assertThat(result.basePoint().monthCount()).isEqualTo(12);
        assertThat(result.basePoint().partialYear()).isFalse();

        assertThat(result.targetPoint().year()).isEqualTo(2026);
        assertThat(result.targetPoint().month()).isNull();
        assertThat(result.targetPoint().monthCount()).isEqualTo(11);
        assertThat(result.targetPoint().partialYear()).isTrue();

        // 2020 avg ~100.0, 2026 YTD avg ~125.0 -> 50,000 EUR becomes ~62,500 EUR
        assertThat(result.adjustedSalary()).isBetween(new BigDecimal("62000.00"), new BigDecimal("63000.00"));
        assertThat(result.cumulativeInflationPct()).isBetween(new BigDecimal("24.00"), new BigDecimal("26.00"));
        assertThat(result.annualizedInflationPct()).isBetween(new BigDecimal("3.50"), new BigDecimal("4.10"));
    }

    @Test
    void calculatesSpecificMonthToMonthAndPre2002DmEquivalent() {
        SalaryCalculationResult result = calculatorService.calculate(
                new SalaryCalculationRequest(
                        "DE",
                        new BigDecimal("3000.00"),
                        SalaryPeriod.MONTHLY,
                        1995,
                        (short) 1,
                        2026,
                        (short) 11));

        // 1995-01 VPI = 70.4, 2026-11 VPI = 125.9 -> 3000 * (125.9 / 70.4) = 5365.06
        assertThat(result.basePoint().vpiValue()).isEqualByComparingTo("70.40");
        assertThat(result.targetPoint().vpiValue()).isEqualByComparingTo("125.90");
        assertThat(result.adjustedSalary()).isEqualByComparingTo("5365.06");
        assertThat(result.originalAnnualSalary()).isEqualByComparingTo("36000.00");
        assertThat(result.adjustedAnnualSalary()).isEqualByComparingTo("64380.72");
        assertThat(result.originalSalaryDm()).isEqualByComparingTo("5867.49");
        assertThat(result.adjustedSalaryDm()).isNull();
    }

    @Test
    void rejectsUnpublishedDec2026AndOutOfRangeYearWithValidBounds() {
        assertThatThrownBy(() -> calculatorService.calculate(
                new SalaryCalculationRequest("DE", new BigDecimal("50000"), SalaryPeriod.ANNUAL, 2020, null, 2026, (short) 12)))
                .isInstanceOf(VpiDataUnavailableException.class)
                .satisfies(ex -> {
                    VpiDataUnavailableException unavailable = (VpiDataUnavailableException) ex;
                    assertThat(unavailable.getEarliestYear()).isEqualTo(1991);
                    assertThat(unavailable.getLatestYear()).isEqualTo(2026);
                    assertThat(unavailable.getLatestPublishedMonth()).isEqualTo((short) 11);
                });

        assertThatThrownBy(() -> calculatorService.calculate(
                SalaryCalculationRequest.ofAnnual(new BigDecimal("50000"), 1990)))
                .isInstanceOf(VpiDataUnavailableException.class)
                .hasMessageContaining("1991 to 2026");
    }
}
