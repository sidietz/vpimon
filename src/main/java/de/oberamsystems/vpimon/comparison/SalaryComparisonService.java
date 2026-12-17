package de.oberamsystems.vpimon.comparison;

import de.oberamsystems.vpimon.history.SalaryHistoryService;
import de.oberamsystems.vpimon.history.SalaryProgressionReport;
import de.oberamsystems.vpimon.history.YearlyProgressionRow;
import de.oberamsystems.vpimon.tariff.TariffCatalogDto;
import de.oberamsystems.vpimon.tariff.TariffService;
import de.oberamsystems.vpimon.tariff.TariffStep;
import de.oberamsystems.vpimon.tariff.TariffTable;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SalaryComparisonService {

    private static final MathContext CALC_PRECISION = MathContext.DECIMAL64;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final SalaryHistoryService salaryHistoryService;
    private final SalaryProfileService salaryProfileService;
    private final SalaryProfilePointRepository pointRepository;
    private final TariffService tariffService;

    @Transactional(readOnly = true)
    public SalaryComparisonReport buildTariffComparisonReport(
            UUID userId,
            UUID tariffTableId,
            UUID tariffEntryId,
            String tariffStep) {
        SalaryProgressionReport historyReport = salaryHistoryService.buildProgressionReport(userId);
        List<SalaryProfileSummary> systemSummaries = salaryProfileService.listSystemProfiles().stream()
                .map(this::toSummary)
                .toList();
        List<SalaryProfileSummary> userSummaries = salaryProfileService.listUserProfiles(userId).stream()
                .map(this::toSummary)
                .toList();

        TariffCatalogDto.SelectedTariff selected =
                tariffService.resolveSelection(tariffTableId, tariffEntryId, tariffStep);
        SalaryProfileSummary selectedSummary = toTariffSummary(selected);

        if (historyReport.isEmpty()) {
            return new SalaryComparisonReport(
                    historyReport.countryCode(),
                    historyReport.earliestAvailableYear(),
                    historyReport.latestYear(),
                    historyReport.latestMonthCount(),
                    historyReport.latestPartialYear(),
                    false,
                    selectedSummary,
                    systemSummaries,
                    userSummaries,
                    List.of(),
                    null,
                    null,
                    null,
                    null,
                    null,
                    0);
        }

        Map<Integer, BigDecimal> vpiByYear = new HashMap<>();
        for (YearlyProgressionRow historyRow : historyReport.yearlyRows()) {
            if (historyRow.annualVpi() != null) {
                vpiByYear.put(historyRow.year(), historyRow.annualVpi());
            }
        }

        List<YearlyComparisonRow> rows = new ArrayList<>(historyReport.yearlyRows().size());
        BigDecimal cumulativeDelta = BigDecimal.ZERO;
        int comparedYears = 0;
        YearlyComparisonRow latestComparedRow = null;

        for (YearlyProgressionRow historyRow : historyReport.yearlyRows()) {
            BigDecimal profileAnnual = evaluateTariffAnnualForYear(selected, historyRow.year(), vpiByYear);
            BigDecimal deltaAnnual = null;
            BigDecimal deltaPct = null;

            if (profileAnnual != null) {
                deltaAnnual = historyRow.activeNominalAnnual()
                        .subtract(profileAnnual)
                        .setScale(2, RoundingMode.HALF_UP);
                if (profileAnnual.compareTo(BigDecimal.ZERO) > 0) {
                    deltaPct = deltaAnnual
                            .divide(profileAnnual, CALC_PRECISION)
                            .multiply(HUNDRED, CALC_PRECISION)
                            .setScale(2, RoundingMode.HALF_UP);
                }
                cumulativeDelta = cumulativeDelta.add(deltaAnnual);
                comparedYears++;
            }

            YearlyComparisonRow row = new YearlyComparisonRow(
                    historyRow.year(),
                    historyRow.annualVpi(),
                    historyRow.yoyInflationPct(),
                    historyRow.partialYear(),
                    historyRow.monthCount(),
                    historyRow.activeNominalAnnual(),
                    historyRow.requiredAnnual(),
                    profileAnnual,
                    deltaAnnual,
                    deltaPct,
                    historyRow.hasNewMilestone());
            rows.add(row);
            if (profileAnnual != null) {
                latestComparedRow = row;
            }
        }

        return new SalaryComparisonReport(
                historyReport.countryCode(),
                historyReport.earliestAvailableYear(),
                historyReport.latestYear(),
                historyReport.latestMonthCount(),
                historyReport.latestPartialYear(),
                true,
                selectedSummary,
                systemSummaries,
                userSummaries,
                rows,
                latestComparedRow != null ? latestComparedRow.userNominalAnnual() : historyReport.latestNominalAnnual(),
                latestComparedRow != null ? latestComparedRow.profileAnnual() : null,
                latestComparedRow != null ? latestComparedRow.deltaAnnual() : null,
                latestComparedRow != null ? latestComparedRow.deltaPct() : null,
                comparedYears > 0 ? cumulativeDelta.setScale(2, RoundingMode.HALF_UP) : null,
                comparedYears);
    }

    BigDecimal evaluateTariffAnnualForYear(
            TariffCatalogDto.SelectedTariff selected,
            int year,
            Map<Integer, BigDecimal> vpiByYear) {
        TariffTable table = selected.table();
        TariffStep active = null;
        for (TariffStep point : selected.historyPoints()) {
            if (point.getEffectiveDate().getYear() <= year) {
                active = point;
            } else {
                break;
            }
        }
        if (active != null) {
            BigDecimal annualBase = table.getSalaryPeriod().toAnnual(active.getAmount());
            return table.getAdditionalCompensationType()
                    .applyToAnnualBase(annualBase, table.getAdditionalCompensationValue());
        }

        // Back-project earliest published tariff step to earlier history years using German VPI ratio
        if (selected.historyPoints().isEmpty()) {
            return null;
        }
        TariffStep earliest = selected.historyPoints().getFirst();
        BigDecimal earliestAnnual = table.getAdditionalCompensationType().applyToAnnualBase(
                table.getSalaryPeriod().toAnnual(earliest.getAmount()),
                table.getAdditionalCompensationValue());
        BigDecimal yearVpi = vpiByYear.get(year);
        BigDecimal earliestVpi = vpiByYear.get(earliest.getEffectiveDate().getYear());
        if (yearVpi != null && earliestVpi != null && earliestVpi.compareTo(BigDecimal.ZERO) > 0) {
            return earliestAnnual
                    .multiply(yearVpi.divide(earliestVpi, CALC_PRECISION), CALC_PRECISION)
                    .setScale(2, RoundingMode.HALF_UP);
        }
        return earliestAnnual;
    }

    private SalaryProfileSummary toTariffSummary(TariffCatalogDto.SelectedTariff selected) {
        TariffTable table = selected.table();
        TariffStep latest = selected.historyPoints().getLast();
        DecimalFormat fmt = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));
        String displayName = table.getName() + " — " + selected.entry().getPayGroup() + " / Stufe " + selected.step();
        String subtitle = table.getRegion() + " | " + fmt.format(latest.getAmount()) + " EUR/mo (ab " + latest.getEffectiveDate() + ")";
        String addComp = formatAdditionalCompensation(
                table.getAdditionalCompensationType(),
                table.getAdditionalCompensationValue(),
                table.getAdditionalCompensationLabel());
        return new SalaryProfileSummary(
                selected.entry().getId(),
                displayName,
                ProfileScope.SYSTEM_WIDE,
                "TARIFF",
                subtitle,
                table.getSource(),
                addComp,
                false,
                false);
    }

    @Transactional(readOnly = true)
    public SalaryComparisonReport buildComparisonReport(UUID userId, UUID requestedProfileId) {
        SalaryProgressionReport historyReport = salaryHistoryService.buildProgressionReport(userId);
        List<SalaryProfile> systemProfiles = salaryProfileService.listSystemProfiles();
        List<SalaryProfile> userProfiles = salaryProfileService.listUserProfiles(userId);

        List<SalaryProfileSummary> systemSummaries = systemProfiles.stream()
                .map(this::toSummary)
                .toList();
        List<SalaryProfileSummary> userSummaries = userProfiles.stream()
                .map(this::toSummary)
                .toList();

        SalaryProfile selected = resolveSelectedProfile(userId, requestedProfileId, systemProfiles, userProfiles);
        SalaryProfileSummary selectedSummary = selected != null ? toSummary(selected) : null;

        if (historyReport.isEmpty() || selected == null) {
            return new SalaryComparisonReport(
                    historyReport.countryCode(),
                    historyReport.earliestAvailableYear(),
                    historyReport.latestYear(),
                    historyReport.latestMonthCount(),
                    historyReport.latestPartialYear(),
                    !historyReport.isEmpty(),
                    selectedSummary,
                    systemSummaries,
                    userSummaries,
                    List.of(),
                    null,
                    null,
                    null,
                    null,
                    null,
                    0);
        }

        List<SalaryProfilePoint> schedulePoints = selected instanceof ScheduleSalaryProfile
                ? pointRepository.findByProfileIdOrderByEffectiveDateAsc(selected.getId())
                : List.of();

        List<YearlyComparisonRow> rows = new ArrayList<>(historyReport.yearlyRows().size());
        BigDecimal cumulativeDelta = BigDecimal.ZERO;
        int comparedYears = 0;
        YearlyComparisonRow latestComparedRow = null;

        for (YearlyProgressionRow historyRow : historyReport.yearlyRows()) {
            BigDecimal profileAnnual = evaluateProfileAnnualForYear(selected, schedulePoints, historyRow.year());
            BigDecimal deltaAnnual = null;
            BigDecimal deltaPct = null;

            if (profileAnnual != null) {
                deltaAnnual = historyRow.activeNominalAnnual()
                        .subtract(profileAnnual)
                        .setScale(2, RoundingMode.HALF_UP);
                if (profileAnnual.compareTo(BigDecimal.ZERO) > 0) {
                    deltaPct = deltaAnnual
                            .divide(profileAnnual, CALC_PRECISION)
                            .multiply(HUNDRED, CALC_PRECISION)
                            .setScale(2, RoundingMode.HALF_UP);
                }
                cumulativeDelta = cumulativeDelta.add(deltaAnnual);
                comparedYears++;
            }

            YearlyComparisonRow row = new YearlyComparisonRow(
                    historyRow.year(),
                    historyRow.annualVpi(),
                    historyRow.yoyInflationPct(),
                    historyRow.partialYear(),
                    historyRow.monthCount(),
                    historyRow.activeNominalAnnual(),
                    historyRow.requiredAnnual(),
                    profileAnnual,
                    deltaAnnual,
                    deltaPct,
                    historyRow.hasNewMilestone());
            rows.add(row);
            if (profileAnnual != null) {
                latestComparedRow = row;
            }
        }

        return new SalaryComparisonReport(
                historyReport.countryCode(),
                historyReport.earliestAvailableYear(),
                historyReport.latestYear(),
                historyReport.latestMonthCount(),
                historyReport.latestPartialYear(),
                true,
                selectedSummary,
                systemSummaries,
                userSummaries,
                rows,
                latestComparedRow != null ? latestComparedRow.userNominalAnnual() : historyReport.latestNominalAnnual(),
                latestComparedRow != null ? latestComparedRow.profileAnnual() : null,
                latestComparedRow != null ? latestComparedRow.deltaAnnual() : null,
                latestComparedRow != null ? latestComparedRow.deltaPct() : null,
                comparedYears > 0 ? cumulativeDelta.setScale(2, RoundingMode.HALF_UP) : null,
                comparedYears);
    }

    BigDecimal evaluateProfileAnnualForYear(
            SalaryProfile profile,
            List<SalaryProfilePoint> sortedPoints,
            int year) {
        BigDecimal annualBase = null;
        if (profile instanceof ScheduleSalaryProfile) {
            SalaryProfilePoint active = null;
            for (SalaryProfilePoint point : sortedPoints) {
                if (point.getEffectiveDate().getYear() <= year) {
                    active = point;
                } else {
                    break;
                }
            }
            if (active != null) {
                annualBase = active.getSalaryPeriod().toAnnual(active.getAmount());
            }
        } else if (profile instanceof FormulaSalaryProfile formula) {
            int startYear = formula.getStartYear();
            if (year >= startYear) {
                int elapsedYears = year - startYear;
                BigDecimal startAnnual = formula.getSalaryPeriod().toAnnual(formula.getStartingAmount());
                BigDecimal factor = BigDecimal.ONE.add(
                        formula.getAnnualIncreasePct().divide(HUNDRED, CALC_PRECISION), CALC_PRECISION);
                annualBase = startAnnual.multiply(factor.pow(elapsedYears, CALC_PRECISION), CALC_PRECISION);
            }
        }

        if (annualBase == null) {
            return null;
        }
        return profile.getAdditionalCompensationType()
                .applyToAnnualBase(annualBase, profile.getAdditionalCompensationValue());
    }

    private SalaryProfile resolveSelectedProfile(
            UUID userId,
            UUID requestedProfileId,
            List<SalaryProfile> systemProfiles,
            List<SalaryProfile> userProfiles) {
        if (requestedProfileId != null) {
            return salaryProfileService.getVisibleProfile(userId, requestedProfileId);
        }
        if (!systemProfiles.isEmpty()) {
            return systemProfiles.getFirst();
        }
        if (!userProfiles.isEmpty()) {
            return userProfiles.getFirst();
        }
        return null;
    }

    private SalaryProfileSummary toSummary(SalaryProfile profile) {
        String subtitle;
        if (profile instanceof ScheduleSalaryProfile schedule) {
            subtitle = schedule.getSourceNote() != null ? schedule.getSourceNote() : "Tariff schedule";
        } else if (profile instanceof FormulaSalaryProfile formula) {
            DecimalFormat fmt = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));
            String periodLabel = formula.getSalaryPeriod().name().toLowerCase(Locale.ROOT);
            subtitle = "From " + formula.getStartYear()
                    + ": " + fmt.format(formula.getStartingAmount()) + " EUR (" + periodLabel + "), +"
                    + formula.getAnnualIncreasePct().stripTrailingZeros().toPlainString() + "% / yr";
        } else {
            subtitle = "";
        }

        String addCompSummary = formatAdditionalCompensation(profile);
        boolean isUserOwned = profile.getScope() == ProfileScope.USER_DEFINED;
        boolean editable = isUserOwned && profile instanceof FormulaSalaryProfile;
        return new SalaryProfileSummary(
                profile.getId(),
                profile.getName(),
                profile.getScope(),
                profile.getProfileKind(),
                subtitle,
                profile.getDescription(),
                addCompSummary,
                editable,
                isUserOwned);
    }

    private String formatAdditionalCompensation(SalaryProfile profile) {
        return formatAdditionalCompensation(
                profile.getAdditionalCompensationType(),
                profile.getAdditionalCompensationValue(),
                profile.getAdditionalCompensationLabel());
    }

    private String formatAdditionalCompensation(
            AdditionalCompensationType type,
            BigDecimal value,
            String label) {
        if (type == null || type == AdditionalCompensationType.NONE
                || value == null || value.compareTo(BigDecimal.ZERO) == 0) {
            return "No additional compensation";
        }
        String formatted = switch (type) {
            case EXTRA_MONTHS -> "+" + value.stripTrailingZeros().toPlainString() + " extra month(s)";
            case PERCENT_OF_BASE -> "+" + value.stripTrailingZeros().toPlainString() + "% of annual base";
            case FIXED_ANNUAL_EUR -> {
                DecimalFormat fmt = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));
                yield "+" + fmt.format(value) + " EUR / yr";
            }
            case NONE -> "No additional compensation";
        };
        if (label != null && !label.isBlank()) {
            return formatted + " (" + label + ")";
        }
        return formatted;
    }
}
