package de.oberamsystems.vpimon.api;

import java.util.List;

public record VpiApiResponse(
        String countryCode,
        String indexBase,
        int earliestYear,
        int latestYear,
        int latestMonth,
        List<VpiAnnualDto> annualSummaries,
        List<VpiMonthDto> monthlyEntries) {
}
