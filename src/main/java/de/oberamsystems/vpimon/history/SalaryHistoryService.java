package de.oberamsystems.vpimon.history;

import de.oberamsystems.vpimon.calculator.InflationCalculatorService;
import de.oberamsystems.vpimon.calculator.SalaryPeriod;
import de.oberamsystems.vpimon.calculator.VpiAvailableRange;
import de.oberamsystems.vpimon.config.TimeZoneConfig;
import de.oberamsystems.vpimon.config.VpiProperties;
import de.oberamsystems.vpimon.user.AppUser;
import de.oberamsystems.vpimon.user.AppUserRepository;
import de.oberamsystems.vpimon.vpi.AnnualVpiSummary;
import de.oberamsystems.vpimon.vpi.VpiEntryRepository;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SalaryHistoryService {

    private static final MathContext CALC_PRECISION = MathContext.DECIMAL64;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final int MAX_LABEL_LENGTH = 200;

    private final SalaryEntryRepository salaryEntryRepository;
    private final AppUserRepository appUserRepository;
    private final VpiEntryRepository vpiEntryRepository;
    private final InflationCalculatorService calculatorService;
    private final VpiProperties vpiProperties;
    private final TimeZoneConfig timeZoneConfig;

    @Transactional(readOnly = true)
    public List<SalaryEntry> listEntries(UUID userId) {
        return salaryEntryRepository.findByUserIdOrderByEffectiveDateAscCreatedAtAsc(userId);
    }

    @Transactional(readOnly = true)
    public SalaryEntry getOwnedEntry(UUID userId, UUID entryId) {
        return salaryEntryRepository.findByIdAndUserId(entryId, userId)
                .orElseThrow(() -> new SalaryHistoryException("Salary entry not found."));
    }

    @Transactional
    public SalaryEntry createEntry(
            UUID userId,
            LocalDate effectiveDate,
            BigDecimal amount,
            SalaryPeriod salaryPeriod,
            String label) {
        String countryCode = vpiProperties.getDefaultCountryCode();
        validateEntryInputs(countryCode, effectiveDate, amount, salaryPeriod);

        AppUser user = appUserRepository.findById(userId)
                .orElseThrow(() -> new SalaryHistoryException("User account not found."));
        OffsetDateTime now = OffsetDateTime.now(timeZoneConfig.getZoneId());

        SalaryEntry entry = new SalaryEntry();
        entry.setUser(user);
        entry.setCountryCode(countryCode);
        entry.setEffectiveDate(effectiveDate);
        entry.setAmount(amount.setScale(2, RoundingMode.HALF_UP));
        entry.setSalaryPeriod(salaryPeriod);
        entry.setLabel(normalizeLabel(label));
        entry.setCreatedAt(now);
        entry.setUpdatedAt(now);
        return salaryEntryRepository.save(entry);
    }

    @Transactional
    public SalaryEntry updateEntry(
            UUID userId,
            UUID entryId,
            LocalDate effectiveDate,
            BigDecimal amount,
            SalaryPeriod salaryPeriod,
            String label) {
        SalaryEntry entry = getOwnedEntry(userId, entryId);
        validateEntryInputs(entry.getCountryCode(), effectiveDate, amount, salaryPeriod);

        entry.setEffectiveDate(effectiveDate);
        entry.setAmount(amount.setScale(2, RoundingMode.HALF_UP));
        entry.setSalaryPeriod(salaryPeriod);
        entry.setLabel(normalizeLabel(label));
        entry.setUpdatedAt(OffsetDateTime.now(timeZoneConfig.getZoneId()));
        return salaryEntryRepository.save(entry);
    }

    @Transactional
    public void deleteEntry(UUID userId, UUID entryId) {
        SalaryEntry entry = getOwnedEntry(userId, entryId);
        salaryEntryRepository.delete(entry);
    }

    @Transactional(readOnly = true)
    public SalaryProgressionReport buildProgressionReport(UUID userId) {
        String countryCode = vpiProperties.getDefaultCountryCode();
        VpiAvailableRange range = calculatorService.getAvailableRange(countryCode);
        List<AnnualVpiSummary> annualSummaries = vpiEntryRepository.findAnnualSummaries(countryCode);
        Map<Integer, AnnualVpiSummary> summaryByYear = new HashMap<>();
        for (AnnualVpiSummary summary : annualSummaries) {
            summaryByYear.put(summary.year(), summary);
        }

        AnnualVpiSummary latestSummary = summaryByYear.get(range.latestYear());
        List<SalaryEntry> entries = salaryEntryRepository.findByUserIdOrderByEffectiveDateAscCreatedAtAsc(userId);
        if (entries.isEmpty()) {
            return new SalaryProgressionReport(
                    countryCode,
                    range.earliestYear(),
                    range.latestYear(),
                    latestSummary.monthCount(),
                    !latestSummary.isCompleteYear(),
                    List.of(),
                    List.of(),
                    null,
                    null,
                    null,
                    null);
        }

        SalaryEntry earliestEntry = entries.getFirst();
        int startYear = earliestEntry.getEffectiveDate().getYear();
        BigDecimal baselineAnnual = earliestEntry.getSalaryPeriod().toAnnual(earliestEntry.getAmount());
        AnnualVpiSummary baselineSummary = summaryByYear.get(startYear);
        BigDecimal baselineVpi = baselineSummary.averageVpi();
        BigDecimal baselineInLatest = baselineAnnual
                .multiply(latestSummary.averageVpi().divide(baselineVpi, CALC_PRECISION), CALC_PRECISION)
                .setScale(2, RoundingMode.HALF_UP);

        List<SalaryEntryView> entryViews = new ArrayList<>(entries.size());
        Set<Integer> milestoneYears = new HashSet<>();
        for (SalaryEntry entry : entries) {
            int entryYear = entry.getEffectiveDate().getYear();
            milestoneYears.add(entryYear);
            BigDecimal nominalAnnual = entry.getSalaryPeriod().toAnnual(entry.getAmount());
            AnnualVpiSummary entrySummary = summaryByYear.get(entryYear);
            BigDecimal adjustedToLatest = nominalAnnual
                    .multiply(latestSummary.averageVpi().divide(entrySummary.averageVpi(), CALC_PRECISION), CALC_PRECISION)
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal realChange = adjustedToLatest.subtract(baselineInLatest).setScale(2, RoundingMode.HALF_UP);
            BigDecimal realChangePct = realChange
                    .divide(baselineInLatest, CALC_PRECISION)
                    .multiply(HUNDRED, CALC_PRECISION)
                    .setScale(2, RoundingMode.HALF_UP);

            entryViews.add(new SalaryEntryView(
                    entry.getId(),
                    entry.getEffectiveDate(),
                    entry.getAmount(),
                    entry.getSalaryPeriod(),
                    entry.getLabel(),
                    nominalAnnual,
                    adjustedToLatest,
                    realChange,
                    realChangePct));
        }

        List<YearlyProgressionRow> yearlyRows = new ArrayList<>();
        for (int year = startYear; year <= range.latestYear(); year++) {
            AnnualVpiSummary yearSummary = summaryByYear.get(year);
            if (yearSummary == null) {
                continue;
            }
            BigDecimal activeNominalAnnual = findActiveNominalAnnualForYear(entries, year);
            BigDecimal requiredAnnual = baselineAnnual
                    .multiply(yearSummary.averageVpi().divide(baselineVpi, CALC_PRECISION), CALC_PRECISION)
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal realDiff = activeNominalAnnual.subtract(requiredAnnual).setScale(2, RoundingMode.HALF_UP);
            BigDecimal realDiffPct = realDiff
                    .divide(requiredAnnual, CALC_PRECISION)
                    .multiply(HUNDRED, CALC_PRECISION)
                    .setScale(2, RoundingMode.HALF_UP);

            BigDecimal yoyPct = null;
            AnnualVpiSummary prevSummary = summaryByYear.get(year - 1);
            if (prevSummary != null) {
                yoyPct = yearSummary.averageVpi()
                        .divide(prevSummary.averageVpi(), CALC_PRECISION)
                        .subtract(BigDecimal.ONE, CALC_PRECISION)
                        .multiply(HUNDRED, CALC_PRECISION)
                        .setScale(2, RoundingMode.HALF_UP);
            }

            yearlyRows.add(new YearlyProgressionRow(
                    year,
                    yearSummary.averageVpi().setScale(2, RoundingMode.HALF_UP),
                    yoyPct,
                    !yearSummary.isCompleteYear(),
                    yearSummary.monthCount(),
                    activeNominalAnnual,
                    requiredAnnual,
                    realDiff,
                    realDiffPct,
                    milestoneYears.contains(year)));
        }

        YearlyProgressionRow latestRow = yearlyRows.getLast();
        return new SalaryProgressionReport(
                countryCode,
                range.earliestYear(),
                range.latestYear(),
                latestSummary.monthCount(),
                !latestSummary.isCompleteYear(),
                entryViews,
                yearlyRows,
                latestRow.activeNominalAnnual(),
                latestRow.requiredAnnual(),
                latestRow.realDifferenceAnnual(),
                latestRow.realDifferencePct());
    }

    private BigDecimal findActiveNominalAnnualForYear(List<SalaryEntry> sortedEntries, int year) {
        SalaryEntry active = sortedEntries.getFirst();
        for (SalaryEntry entry : sortedEntries) {
            if (entry.getEffectiveDate().getYear() <= year) {
                active = entry;
            } else {
                break;
            }
        }
        return active.getSalaryPeriod().toAnnual(active.getAmount());
    }

    private void validateEntryInputs(
            String countryCode,
            LocalDate effectiveDate,
            BigDecimal amount,
            SalaryPeriod salaryPeriod) {
        if (effectiveDate == null) {
            throw new SalaryHistoryException("Effective date is required.");
        }
        VpiAvailableRange range = calculatorService.getAvailableRange(countryCode);
        int year = effectiveDate.getYear();
        if (year < range.earliestYear() || year > range.latestYear()) {
            throw new SalaryHistoryException(
                    "Effective date year must be between " + range.earliestYear() + " and " + range.latestYear() + ".");
        }
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new SalaryHistoryException("Salary amount must be greater than zero.");
        }
        if (amount.stripTrailingZeros().scale() > 2) {
            throw new SalaryHistoryException("Salary amount must have at most 2 decimal places.");
        }
        if (salaryPeriod == null) {
            throw new SalaryHistoryException("Salary period is required.");
        }
    }

    private String normalizeLabel(String label) {
        if (label == null || label.isBlank()) {
            return null;
        }
        String trimmed = label.trim();
        return trimmed.length() > MAX_LABEL_LENGTH ? trimmed.substring(0, MAX_LABEL_LENGTH) : trimmed;
    }
}
