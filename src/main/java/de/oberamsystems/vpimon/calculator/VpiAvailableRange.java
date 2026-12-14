package de.oberamsystems.vpimon.calculator;

public record VpiAvailableRange(
        String countryCode,
        int earliestYear,
        short earliestMonth,
        int latestYear,
        short latestMonth) {
}
