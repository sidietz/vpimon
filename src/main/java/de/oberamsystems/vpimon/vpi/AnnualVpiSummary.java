package de.oberamsystems.vpimon.vpi;

import java.math.BigDecimal;
import java.math.MathContext;

public record AnnualVpiSummary(
        String countryCode,
        int year,
        BigDecimal averageVpi,
        long monthCount) {

    public static AnnualVpiSummary fromSum(String countryCode, int year, BigDecimal sumVpi, long monthCount) {
        if (monthCount <= 0 || sumVpi == null) {
            throw new IllegalArgumentException("At least one published month is required to compute annual average VPI");
        }
        BigDecimal average = sumVpi.divide(BigDecimal.valueOf(monthCount), MathContext.DECIMAL64);
        return new AnnualVpiSummary(countryCode, year, average, monthCount);
    }

    public boolean isCompleteYear() {
        return monthCount == 12;
    }
}
