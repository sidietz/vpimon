package de.oberamsystems.vpimon.tariff;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public final class TariffCatalogDto {

    private TariffCatalogDto() {}

    public record TableOption(
            UUID id,
            String tableCode,
            String profile,
            String name,
            String region,
            List<EntryOption> entries) {}

    public record EntryOption(
            UUID id,
            String payGroup,
            List<StepOption> steps) {}

    public record StepOption(
            String step,
            BigDecimal latestAmount) {}

    public record SelectedTariff(
            TariffTable table,
            TariffEntry entry,
            String step,
            List<TariffStep> historyPoints) {}
}
