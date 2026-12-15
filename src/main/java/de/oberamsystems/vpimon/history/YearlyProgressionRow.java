package de.oberamsystems.vpimon.history;

import java.math.BigDecimal;

public record YearlyProgressionRow(
        int year,
        BigDecimal annualVpi,
        BigDecimal yoyInflationPct,
        boolean partialYear,
        long monthCount,
        BigDecimal activeNominalAnnual,
        BigDecimal requiredAnnual,
        BigDecimal realDifferenceAnnual,
        BigDecimal realDifferencePct,
        boolean hasNewMilestone) {
}
