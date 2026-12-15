package de.oberamsystems.vpimon.api;

import java.math.BigDecimal;

public record VpiAnnualDto(
        int year,
        BigDecimal averageVpi,
        long monthCount,
        boolean partialYear) {
}
