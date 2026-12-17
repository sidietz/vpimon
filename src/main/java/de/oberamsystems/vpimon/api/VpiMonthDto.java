package de.oberamsystems.vpimon.api;

import java.math.BigDecimal;

public record VpiMonthDto(
        int year,
        int month,
        BigDecimal vpiValue,
        BigDecimal momChangePct) {
}
