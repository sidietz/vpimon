package de.oberamsystems.vpimon.history;

import de.oberamsystems.vpimon.calculator.SalaryPeriod;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record SalaryEntryView(
        UUID id,
        LocalDate effectiveDate,
        BigDecimal amount,
        SalaryPeriod salaryPeriod,
        String label,
        BigDecimal nominalAnnual,
        BigDecimal adjustedToLatestAnnual,
        BigDecimal realChangeVsBaselineAnnual,
        BigDecimal realChangeVsBaselinePct) {
}
