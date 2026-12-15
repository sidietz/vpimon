package de.oberamsystems.vpimon.comparison;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

public enum AdditionalCompensationType {
    NONE("None"),
    EXTRA_MONTHS("Extra Monthly Salaries"),
    PERCENT_OF_BASE("Percent of Annual Base (%)"),
    FIXED_ANNUAL_EUR("Fixed Annual Bonus (EUR)");

    private static final BigDecimal TWELVE = BigDecimal.valueOf(12);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final String displayName;

    AdditionalCompensationType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public BigDecimal applyToAnnualBase(BigDecimal annualBase, BigDecimal value) {
        if (annualBase == null) {
            return null;
        }
        BigDecimal effectiveValue = value != null ? value : BigDecimal.ZERO;
        BigDecimal total = switch (this) {
            case NONE -> annualBase;
            case FIXED_ANNUAL_EUR -> annualBase.add(effectiveValue);
            case PERCENT_OF_BASE -> annualBase.add(
                    annualBase.multiply(effectiveValue.divide(HUNDRED, MathContext.DECIMAL64), MathContext.DECIMAL64));
            case EXTRA_MONTHS -> annualBase.add(
                    annualBase.divide(TWELVE, MathContext.DECIMAL64)
                            .multiply(effectiveValue, MathContext.DECIMAL64));
        };
        return total.setScale(2, RoundingMode.HALF_UP);
    }
}
