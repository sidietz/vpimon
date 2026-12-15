package de.oberamsystems.vpimon.comparison;

import java.math.BigDecimal;
import java.util.List;

public record SalaryComparisonReport(
        String countryCode,
        int earliestAvailableYear,
        int latestYear,
        long latestMonthCount,
        boolean latestYearPartial,
        boolean userHasHistory,
        SalaryProfileSummary selectedProfile,
        List<SalaryProfileSummary> systemProfiles,
        List<SalaryProfileSummary> userProfiles,
        List<YearlyComparisonRow> yearlyRows,
        BigDecimal latestUserAnnual,
        BigDecimal latestProfileAnnual,
        BigDecimal latestDeltaAnnual,
        BigDecimal latestDeltaPct,
        BigDecimal cumulativeDeltaAnnual,
        int comparedYearCount) {

    public boolean hasComparisonData() {
        return userHasHistory && selectedProfile != null && comparedYearCount > 0;
    }

    public boolean isLatestAhead() {
        return latestDeltaAnnual != null && latestDeltaAnnual.compareTo(BigDecimal.ZERO) > 0;
    }

    public boolean isLatestBehind() {
        return latestDeltaAnnual != null && latestDeltaAnnual.compareTo(BigDecimal.ZERO) < 0;
    }

    public boolean isCumulativeAhead() {
        return cumulativeDeltaAnnual != null && cumulativeDeltaAnnual.compareTo(BigDecimal.ZERO) > 0;
    }

    public boolean isCumulativeBehind() {
        return cumulativeDeltaAnnual != null && cumulativeDeltaAnnual.compareTo(BigDecimal.ZERO) < 0;
    }
}
