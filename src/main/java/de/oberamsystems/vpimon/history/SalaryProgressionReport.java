package de.oberamsystems.vpimon.history;

import java.math.BigDecimal;
import java.util.List;

public record SalaryProgressionReport(
        String countryCode,
        int earliestAvailableYear,
        int latestYear,
        long latestMonthCount,
        boolean latestPartialYear,
        List<SalaryEntryView> entries,
        List<YearlyProgressionRow> yearlyRows,
        BigDecimal latestNominalAnnual,
        BigDecimal latestRequiredAnnual,
        BigDecimal latestRealDifferenceAnnual,
        BigDecimal latestRealDifferencePct) {

    public boolean isEmpty() {
        return entries.isEmpty();
    }
}
