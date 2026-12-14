package de.oberamsystems.vpimon.calculator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import de.oberamsystems.vpimon.config.VpiProperties;
import de.oberamsystems.vpimon.vpi.AnnualVpiSummary;
import de.oberamsystems.vpimon.vpi.VpiEntry;
import de.oberamsystems.vpimon.vpi.VpiEntryRepository;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class InflationCalculatorServiceTest {

    private VpiEntryRepository repository;
    private InflationCalculatorService service;

    @BeforeEach
    void setUp() {
        repository = mock(VpiEntryRepository.class);
        VpiProperties properties = new VpiProperties();
        service = new InflationCalculatorService(repository, properties);

        VpiEntry earliest = entry("DE", 1991, 1, "60.50");
        VpiEntry latest = entry("DE", 2026, 11, "125.90");
        when(repository.findFirstByCountryCodeAndVpiValueIsNotNullOrderByYearAscMonthAsc("DE"))
                .thenReturn(Optional.of(earliest));
        when(repository.findFirstByCountryCodeAndVpiValueIsNotNullOrderByYearDescMonthDesc("DE"))
                .thenReturn(Optional.of(latest));
    }

    @Test
    void calculatesForwardAnnualAdjustmentWithDefaultTargetYear() {
        when(repository.findAnnualSummary("DE", 2020))
                .thenReturn(Optional.of(new AnnualVpiSummary("DE", 2020, new BigDecimal("100.00"), 12)));
        when(repository.findAnnualSummary("DE", 2026))
                .thenReturn(Optional.of(new AnnualVpiSummary("DE", 2026, new BigDecimal("125.00"), 11)));

        SalaryCalculationResult result = service.calculate(
                SalaryCalculationRequest.ofAnnual(new BigDecimal("50000"), 2020));

        assertThat(result.countryCode()).isEqualTo("DE");
        assertThat(result.salaryPeriod()).isEqualTo(SalaryPeriod.ANNUAL);
        assertThat(result.originalSalary()).isEqualByComparingTo("50000.00");
        assertThat(result.adjustedSalary()).isEqualByComparingTo("62500.00");
        assertThat(result.originalAnnualSalary()).isEqualByComparingTo("50000.00");
        assertThat(result.originalMonthlySalary()).isEqualByComparingTo("4166.67");
        assertThat(result.adjustedAnnualSalary()).isEqualByComparingTo("62500.00");
        assertThat(result.adjustedMonthlySalary()).isEqualByComparingTo("5208.33");
        assertThat(result.absoluteDifference()).isEqualByComparingTo("12500.00");
        assertThat(result.cumulativeInflationPct()).isEqualByComparingTo("25.00");
        assertThat(result.purchasingPowerFactor()).isEqualByComparingTo("0.8000");
        assertThat(result.annualizedInflationPct()).isEqualByComparingTo("3.79");
        assertThat(result.originalSalaryDm()).isNull();
        assertThat(result.adjustedSalaryDm()).isNull();
        assertThat(result.basePoint().partialYear()).isFalse();
        assertThat(result.targetPoint().partialYear()).isTrue();
        assertThat(result.targetPoint().monthCount()).isEqualTo(11);
    }

    @Test
    void calculatesMonthlySalaryAndCompanionAnnualValues() {
        when(repository.findAnnualSummary("DE", 2020))
                .thenReturn(Optional.of(new AnnualVpiSummary("DE", 2020, new BigDecimal("100.00"), 12)));
        when(repository.findAnnualSummary("DE", 2025))
                .thenReturn(Optional.of(new AnnualVpiSummary("DE", 2025, new BigDecimal("120.00"), 12)));

        SalaryCalculationResult result = service.calculate(
                new SalaryCalculationRequest("DE", new BigDecimal("3000"), SalaryPeriod.MONTHLY, 2020, null, 2025, null));

        assertThat(result.salaryPeriod()).isEqualTo(SalaryPeriod.MONTHLY);
        assertThat(result.originalSalary()).isEqualByComparingTo("3000.00");
        assertThat(result.adjustedSalary()).isEqualByComparingTo("3600.00");
        assertThat(result.originalMonthlySalary()).isEqualByComparingTo("3000.00");
        assertThat(result.originalAnnualSalary()).isEqualByComparingTo("36000.00");
        assertThat(result.adjustedMonthlySalary()).isEqualByComparingTo("3600.00");
        assertThat(result.adjustedAnnualSalary()).isEqualByComparingTo("43200.00");
    }

    @Test
    void includesDmEquivalentForPre2002GermanSalariesOnly() {
        when(repository.findAnnualSummary("DE", 1995))
                .thenReturn(Optional.of(new AnnualVpiSummary("DE", 1995, new BigDecimal("70.00"), 12)));
        when(repository.findAnnualSummary("DE", 2020))
                .thenReturn(Optional.of(new AnnualVpiSummary("DE", 2020, new BigDecimal("100.00"), 12)));

        // Forward from 1995 -> 2020: originalSalaryDm populated, adjustedSalaryDm null
        SalaryCalculationResult forward = service.calculate(
                SalaryCalculationRequest.ofAnnual(new BigDecimal("10000"), 1995, 2020));
        assertThat(forward.originalSalaryDm()).isEqualByComparingTo("19558.30");
        assertThat(forward.adjustedSalaryDm()).isNull();

        // Backward from 2020 -> 1995: originalSalaryDm null, adjustedSalaryDm populated
        SalaryCalculationResult backward = service.calculate(
                SalaryCalculationRequest.ofAnnual(new BigDecimal("10000"), 2020, 1995));
        assertThat(backward.originalSalaryDm()).isNull();
        assertThat(backward.adjustedSalary()).isEqualByComparingTo("7000.00");
        assertThat(backward.adjustedSalaryDm()).isEqualByComparingTo("13690.81");
        assertThat(backward.cumulativeInflationPct()).isEqualByComparingTo("-30.00");
        assertThat(backward.annualizedInflationPct()).isNegative();
    }

    @Test
    void omitsDmEquivalentForNonGermanCountryBefore2002() {
        VpiEntry earliestAt = entry("AT", 1995, 1, "70.00");
        VpiEntry latestAt = entry("AT", 2020, 12, "100.00");
        when(repository.findFirstByCountryCodeAndVpiValueIsNotNullOrderByYearAscMonthAsc("AT"))
                .thenReturn(Optional.of(earliestAt));
        when(repository.findFirstByCountryCodeAndVpiValueIsNotNullOrderByYearDescMonthDesc("AT"))
                .thenReturn(Optional.of(latestAt));
        when(repository.findAnnualSummary("AT", 1995))
                .thenReturn(Optional.of(new AnnualVpiSummary("AT", 1995, new BigDecimal("70.00"), 12)));
        when(repository.findAnnualSummary("AT", 2020))
                .thenReturn(Optional.of(new AnnualVpiSummary("AT", 2020, new BigDecimal("100.00"), 12)));

        SalaryCalculationResult result = service.calculate(
                new SalaryCalculationRequest("AT", new BigDecimal("10000"), SalaryPeriod.ANNUAL, 1995, null, 2020, null));

        assertThat(result.originalSalaryDm()).isNull();
        assertThat(result.adjustedSalaryDm()).isNull();
    }

    @Test
    void handlesSamePeriodWithZeroInflation() {
        when(repository.findAnnualSummary("DE", 2020))
                .thenReturn(Optional.of(new AnnualVpiSummary("DE", 2020, new BigDecimal("100.00"), 12)));

        SalaryCalculationResult result = service.calculate(
                SalaryCalculationRequest.ofAnnual(new BigDecimal("42000"), 2020, 2020));

        assertThat(result.adjustedSalary()).isEqualByComparingTo("42000.00");
        assertThat(result.absoluteDifference()).isEqualByComparingTo("0.00");
        assertThat(result.cumulativeInflationPct()).isEqualByComparingTo("0.00");
        assertThat(result.purchasingPowerFactor()).isEqualByComparingTo("1.0000");
        assertThat(result.annualizedInflationPct()).isEqualByComparingTo("0.00");
    }

    @Test
    void rejectsInvalidInputsAndUnpublishedPlaceholderMonth() {
        assertThatThrownBy(() -> service.calculate(
                SalaryCalculationRequest.ofAnnual(BigDecimal.ZERO, 2020)))
                .isInstanceOf(InvalidCalculationRequestException.class)
                .hasMessageContaining("greater than zero");

        assertThatThrownBy(() -> service.calculate(
                new SalaryCalculationRequest("DE", new BigDecimal("50000"), SalaryPeriod.ANNUAL, 2020, (short) 13, 2025, null)))
                .isInstanceOf(InvalidCalculationRequestException.class)
                .hasMessageContaining("between 1 and 12");

        // Dec 2026 placeholder has vpiValue == null
        VpiEntry placeholder = new VpiEntry();
        placeholder.setCountryCode("DE");
        placeholder.setYear(2026);
        placeholder.setMonth((short) 12);
        placeholder.setVpiValue(null);
        when(repository.findAnnualSummary("DE", 2020))
                .thenReturn(Optional.of(new AnnualVpiSummary("DE", 2020, new BigDecimal("100.00"), 12)));
        when(repository.findByCountryCodeAndYearAndMonth("DE", 2026, (short) 12))
                .thenReturn(Optional.of(placeholder));

        assertThatThrownBy(() -> service.calculate(
                new SalaryCalculationRequest("DE", new BigDecimal("50000"), SalaryPeriod.ANNUAL, 2020, null, 2026, (short) 12)))
                .isInstanceOf(VpiDataUnavailableException.class)
                .hasMessageContaining("2026-12")
                .hasMessageContaining("1991-01 to 2026-11");
    }

    private VpiEntry entry(String countryCode, int year, int month, String vpi) {
        VpiEntry e = new VpiEntry();
        e.setCountryCode(countryCode);
        e.setYear(year);
        e.setMonth((short) month);
        e.setVpiValue(new BigDecimal(vpi));
        return e;
    }
}
