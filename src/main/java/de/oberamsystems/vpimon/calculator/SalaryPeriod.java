package de.oberamsystems.vpimon.calculator;

import java.math.BigDecimal;
import java.math.RoundingMode;

public enum SalaryPeriod {
    ANNUAL,
    MONTHLY;

    private static final BigDecimal MONTHS_PER_YEAR = BigDecimal.valueOf(12);

    public BigDecimal toAnnual(BigDecimal amount) {
        return switch (this) {
            case ANNUAL -> amount.setScale(2, RoundingMode.HALF_UP);
            case MONTHLY -> amount.multiply(MONTHS_PER_YEAR).setScale(2, RoundingMode.HALF_UP);
        };
    }

    public BigDecimal toMonthly(BigDecimal amount) {
        return switch (this) {
            case ANNUAL -> amount.divide(MONTHS_PER_YEAR, 2, RoundingMode.HALF_UP);
            case MONTHLY -> amount.setScale(2, RoundingMode.HALF_UP);
        };
    }
}
