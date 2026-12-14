package de.oberamsystems.vpimon.calculator;

import de.oberamsystems.vpimon.config.VpiProperties;
import de.oberamsystems.vpimon.vpi.AnnualVpiSummary;
import de.oberamsystems.vpimon.vpi.VpiEntry;
import de.oberamsystems.vpimon.vpi.VpiEntryRepository;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Objects;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class InflationCalculatorService {

    public static final BigDecimal DM_PER_EUR = new BigDecimal("1.95583");
    public static final int EURO_CASH_YEAR = 2002;

    private static final String GERMANY_COUNTRY_CODE = "DE";
    private static final Pattern ISO_COUNTRY_CODE = Pattern.compile("^[A-Z]{2}$");
    private static final MathContext CALC_PRECISION = MathContext.DECIMAL64;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final VpiEntryRepository repository;
    private final VpiProperties vpiProperties;

    public VpiAvailableRange getAvailableRange(String countryCode) {
        String normalizedCountry = normalizeAndValidateCountryCode(countryCode);
        VpiEntry earliest = repository
                .findFirstByCountryCodeAndVpiValueIsNotNullOrderByYearAscMonthAsc(normalizedCountry)
                .orElseThrow(() -> new VpiDataUnavailableException(
                        "No published VPI data available for country '" + normalizedCountry + "'",
                        normalizedCountry));
        VpiEntry latest = repository
                .findFirstByCountryCodeAndVpiValueIsNotNullOrderByYearDescMonthDesc(normalizedCountry)
                .orElseThrow(() -> new VpiDataUnavailableException(
                        "No published VPI data available for country '" + normalizedCountry + "'",
                        normalizedCountry));

        return new VpiAvailableRange(
                normalizedCountry,
                earliest.getYear(),
                earliest.getMonth(),
                latest.getYear(),
                latest.getMonth());
    }

    public SalaryCalculationResult calculate(SalaryCalculationRequest request) {
        if (request == null) {
            throw new InvalidCalculationRequestException("Calculation request must not be null");
        }

        String countryCode = normalizeAndValidateCountryCode(request.countryCode());
        BigDecimal originalSalary = validateSalary(request.salary());
        SalaryPeriod salaryPeriod = request.salaryPeriod() != null ? request.salaryPeriod() : SalaryPeriod.ANNUAL;

        if (request.baseYear() == null) {
            throw new InvalidCalculationRequestException("Base year is required");
        }
        validateOptionalMonth(request.baseMonth(), "Base month");
        validateOptionalMonth(request.targetMonth(), "Target month");

        VpiAvailableRange range = getAvailableRange(countryCode);
        int baseYear = request.baseYear();
        int targetYear = request.targetYear() != null ? request.targetYear() : range.latestYear();

        VpiPoint basePoint = resolveVpiPoint(countryCode, baseYear, request.baseMonth(), range);
        VpiPoint targetPoint = resolveVpiPoint(countryCode, targetYear, request.targetMonth(), range);

        BigDecimal indexRatio = targetPoint.vpiValue().divide(basePoint.vpiValue(), CALC_PRECISION);
        BigDecimal adjustedSalary = originalSalary.multiply(indexRatio, CALC_PRECISION)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal absoluteDifference = adjustedSalary.subtract(originalSalary)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal cumulativeInflationPct = indexRatio.subtract(BigDecimal.ONE, CALC_PRECISION)
                .multiply(HUNDRED, CALC_PRECISION)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal purchasingPowerFactor = basePoint.vpiValue()
                .divide(targetPoint.vpiValue(), 4, RoundingMode.HALF_UP);
        BigDecimal annualizedInflationPct = computeAnnualizedInflationPct(basePoint, targetPoint, indexRatio);

        BigDecimal originalAnnualSalary = salaryPeriod.toAnnual(originalSalary);
        BigDecimal originalMonthlySalary = salaryPeriod.toMonthly(originalSalary);
        BigDecimal adjustedAnnualSalary = salaryPeriod.toAnnual(adjustedSalary);
        BigDecimal adjustedMonthlySalary = salaryPeriod.toMonthly(adjustedSalary);

        BigDecimal originalSalaryDm = convertToDmIfApplicable(countryCode, basePoint.year(), originalSalary);
        BigDecimal adjustedSalaryDm = convertToDmIfApplicable(countryCode, targetPoint.year(), adjustedSalary);

        return new SalaryCalculationResult(
                countryCode,
                salaryPeriod,
                originalSalary,
                adjustedSalary,
                originalAnnualSalary,
                originalMonthlySalary,
                adjustedAnnualSalary,
                adjustedMonthlySalary,
                originalSalaryDm,
                adjustedSalaryDm,
                absoluteDifference,
                cumulativeInflationPct,
                purchasingPowerFactor,
                annualizedInflationPct,
                basePoint,
                targetPoint);
    }

    private VpiPoint resolveVpiPoint(String countryCode, int year, Short month, VpiAvailableRange range) {
        if (month != null) {
            VpiEntry entry = repository.findByCountryCodeAndYearAndMonth(countryCode, year, month)
                    .filter(e -> e.getVpiValue() != null)
                    .orElseThrow(() -> new VpiDataUnavailableException(
                            String.format(
                                    "No published VPI data for %s %d-%02d (available range: %d-%02d to %d-%02d)",
                                    countryCode,
                                    year,
                                    month,
                                    range.earliestYear(),
                                    range.earliestMonth(),
                                    range.latestYear(),
                                    range.latestMonth()),
                            range));
            return new VpiPoint(year, month, entry.getVpiValue(), 1L, false);
        }

        AnnualVpiSummary summary = repository.findAnnualSummary(countryCode, year)
                .orElseThrow(() -> new VpiDataUnavailableException(
                        String.format(
                                "No published VPI data for %s year %d (available years: %d to %d)",
                                countryCode, year, range.earliestYear(), range.latestYear()),
                        range));
        return new VpiPoint(year, null, summary.averageVpi(), summary.monthCount(), !summary.isCompleteYear());
    }

    private BigDecimal computeAnnualizedInflationPct(
            VpiPoint basePoint, VpiPoint targetPoint, BigDecimal indexRatio) {
        if (basePoint.year() == targetPoint.year()
                && Objects.equals(basePoint.month(), targetPoint.month())) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }

        double yearsDiff;
        if (basePoint.month() != null && targetPoint.month() != null) {
            int monthsDiff = (targetPoint.year() - basePoint.year()) * 12
                    + (targetPoint.month() - basePoint.month());
            yearsDiff = monthsDiff / 12.0;
        } else {
            yearsDiff = targetPoint.year() - basePoint.year();
        }

        if (Math.abs(yearsDiff) < 1.0) {
            return null;
        }

        double cagr = (Math.pow(indexRatio.doubleValue(), 1.0 / Math.abs(yearsDiff)) - 1.0) * 100.0;
        return BigDecimal.valueOf(cagr).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal convertToDmIfApplicable(String countryCode, int year, BigDecimal eurAmount) {
        if (GERMANY_COUNTRY_CODE.equals(countryCode) && year < EURO_CASH_YEAR) {
            return eurAmount.multiply(DM_PER_EUR, CALC_PRECISION).setScale(2, RoundingMode.HALF_UP);
        }
        return null;
    }

    private String normalizeAndValidateCountryCode(String countryCode) {
        String effective = (countryCode == null || countryCode.isBlank())
                ? vpiProperties.getDefaultCountryCode()
                : countryCode.trim();
        if (effective == null || !ISO_COUNTRY_CODE.matcher(effective).matches()) {
            throw new InvalidCalculationRequestException(
                    "Invalid ISO 3166-1 alpha-2 country code: '" + countryCode + "'");
        }
        return effective;
    }

    private BigDecimal validateSalary(BigDecimal salary) {
        if (salary == null || salary.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidCalculationRequestException("Salary must be greater than zero");
        }
        if (salary.stripTrailingZeros().scale() > 2) {
            throw new InvalidCalculationRequestException("Salary must have at most 2 decimal places");
        }
        return salary.setScale(2, RoundingMode.HALF_UP);
    }

    private void validateOptionalMonth(Short month, String label) {
        if (month != null && (month < 1 || month > 12)) {
            throw new InvalidCalculationRequestException(label + " must be between 1 and 12");
        }
    }
}
