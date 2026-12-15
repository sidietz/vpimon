package de.oberamsystems.vpimon.comparison;

import java.math.BigDecimal;

public record YearlyComparisonRow(
        int year,
        BigDecimal annualVpi,
        BigDecimal yoyInflationPct,
        boolean partialYear,
        long monthCount,
        BigDecimal userNominalAnnual,
        BigDecimal userRequiredAnnual,
        BigDecimal profileAnnual,
        BigDecimal deltaAnnual,
        BigDecimal deltaPct,
        boolean userMilestone) {

    public boolean hasProfileData() {
        return profileAnnual != null;
    }

    public boolean isAhead() {
        return deltaAnnual != null && deltaAnnual.compareTo(BigDecimal.ZERO) > 0;
    }

    public boolean isBehind() {
        return deltaAnnual != null && deltaAnnual.compareTo(BigDecimal.ZERO) < 0;
    }
}
