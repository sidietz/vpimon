package de.oberamsystems.vpimon.calculator;

import java.math.BigDecimal;
import java.math.RoundingMode;

public record VpiPoint(
        int year,
        Short month,
        BigDecimal vpiValue,
        long monthCount,
        boolean partialYear) {

    public BigDecimal displayVpiValue() {
        return vpiValue.setScale(2, RoundingMode.HALF_UP);
    }

    public boolean isSpecificMonth() {
        return month != null;
    }
}
