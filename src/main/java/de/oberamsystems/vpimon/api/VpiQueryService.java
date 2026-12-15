package de.oberamsystems.vpimon.api;

import de.oberamsystems.vpimon.calculator.InflationCalculatorService;
import de.oberamsystems.vpimon.calculator.InvalidCalculationRequestException;
import de.oberamsystems.vpimon.calculator.SalaryCalculationRequest;
import de.oberamsystems.vpimon.calculator.SalaryCalculationResult;
import de.oberamsystems.vpimon.calculator.SalaryPeriod;
import de.oberamsystems.vpimon.calculator.VpiAvailableRange;
import de.oberamsystems.vpimon.calculator.VpiDataUnavailableException;
import de.oberamsystems.vpimon.config.VpiProperties;
import de.oberamsystems.vpimon.vpi.AnnualVpiSummary;
import de.oberamsystems.vpimon.vpi.VpiEntry;
import de.oberamsystems.vpimon.vpi.VpiEntryRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class VpiQueryService {

    private final InflationCalculatorService calculatorService;
    private final VpiEntryRepository vpiEntryRepository;
    private final VpiProperties vpiProperties;

    @Transactional(readOnly = true)
    public VpiApiResponse getVpiSummary(String countryCode, Integer year) {
        String resolvedCountry = resolveCountryCode(countryCode);
        VpiAvailableRange range = calculatorService.getAvailableRange(resolvedCountry);

        if (year != null) {
            if (year < 1900 || year > 2200) {
                throw new InvalidCalculationRequestException("Year must be between 1900 and 2200.");
            }
            AnnualVpiSummary summary = vpiEntryRepository.findAnnualSummary(resolvedCountry, year)
                    .orElseThrow(() -> new VpiDataUnavailableException(
                            "No VPI data available for " + resolvedCountry + " in year " + year + ".",
                            range));
            List<VpiMonthDto> months = vpiEntryRepository
                    .findByCountryCodeAndYearOrderByMonthAsc(resolvedCountry, year)
                    .stream()
                    .filter(e -> e.getVpiValue() != null)
                    .map(this::toMonthDto)
                    .toList();
            return new VpiApiResponse(
                    resolvedCountry,
                    "2020=100",
                    range.earliestYear(),
                    range.latestYear(),
                    range.latestMonth(),
                    List.of(toAnnualDto(summary)),
                    months);
        }

        List<VpiAnnualDto> annualSummaries = vpiEntryRepository.findAnnualSummaries(resolvedCountry).stream()
                .map(this::toAnnualDto)
                .toList();
        return new VpiApiResponse(
                resolvedCountry,
                "2020=100",
                range.earliestYear(),
                range.latestYear(),
                range.latestMonth(),
                annualSummaries,
                List.of());
    }

    @Transactional(readOnly = true)
    public SalaryCalculationApiResponse calculate(
            BigDecimal salary,
            Integer baseYear,
            Integer baseMonth,
            Integer targetYear,
            Integer targetMonth,
            SalaryPeriod period,
            String countryCode) {
        String resolvedCountry = resolveCountryCode(countryCode);
        SalaryPeriod resolvedPeriod = period != null ? period : SalaryPeriod.ANNUAL;
        Short baseMonthShort = toMonthShort(baseMonth, "baseMonth");
        Short targetMonthShort = toMonthShort(targetMonth, "targetMonth");

        SalaryCalculationResult result = calculatorService.calculate(new SalaryCalculationRequest(
                resolvedCountry,
                salary,
                resolvedPeriod,
                baseYear,
                baseMonthShort,
                targetYear,
                targetMonthShort));
        return SalaryCalculationApiResponse.from(result);
    }

    private String resolveCountryCode(String countryCode) {
        if (countryCode == null || countryCode.isBlank()) {
            return vpiProperties.getDefaultCountryCode();
        }
        String normalized = countryCode.trim().toUpperCase(Locale.ROOT);
        if (!normalized.matches("^[A-Z]{2}$")) {
            throw new InvalidCalculationRequestException("Country code must be a 2-letter ISO code (e.g., DE).");
        }
        return normalized;
    }

    private Short toMonthShort(Integer month, String fieldName) {
        if (month == null) {
            return null;
        }
        if (month < 1 || month > 12) {
            throw new InvalidCalculationRequestException(fieldName + " must be between 1 and 12.");
        }
        return month.shortValue();
    }

    private VpiAnnualDto toAnnualDto(AnnualVpiSummary summary) {
        return new VpiAnnualDto(
                summary.year(),
                summary.averageVpi().setScale(2, RoundingMode.HALF_UP),
                summary.monthCount(),
                !summary.isCompleteYear());
    }

    private VpiMonthDto toMonthDto(VpiEntry entry) {
        return new VpiMonthDto(
                entry.getYear(),
                entry.getMonth(),
                entry.getVpiValue(),
                entry.getMomChangePct());
    }
}
