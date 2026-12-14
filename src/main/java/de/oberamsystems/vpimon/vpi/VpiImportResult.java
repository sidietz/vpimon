package de.oberamsystems.vpimon.vpi;

public record VpiImportResult(
        String countryCode,
        int inserted,
        int updated,
        int unchanged,
        int totalProcessed) {
}
