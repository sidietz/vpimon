package de.oberamsystems.vpimon.vpi;

import java.math.BigDecimal;

public record VpiCsvRow(
        int year,
        short month,
        BigDecimal vpiValue,
        BigDecimal momChangePct) {
}
