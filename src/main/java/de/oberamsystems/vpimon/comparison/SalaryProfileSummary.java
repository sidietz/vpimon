package de.oberamsystems.vpimon.comparison;

import java.util.UUID;

public record SalaryProfileSummary(
        UUID id,
        String name,
        ProfileScope scope,
        String profileKind,
        String subtitle,
        String description,
        String additionalCompensationSummary,
        boolean editable,
        boolean deletable) {

    public boolean isSystemWide() {
        return scope == ProfileScope.SYSTEM_WIDE;
    }

    public boolean isFormula() {
        return "FORMULA".equals(profileKind);
    }
}
