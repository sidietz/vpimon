package de.oberamsystems.vpimon.tariff;

import de.oberamsystems.vpimon.calculator.SalaryPeriod;
import de.oberamsystems.vpimon.comparison.AdditionalCompensationType;
import de.oberamsystems.vpimon.comparison.SalaryComparisonException;
import de.oberamsystems.vpimon.config.TimeZoneConfig;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TariffService {

    private final TariffTableRepository tableRepository;
    private final TariffEntryRepository entryRepository;
    private final TariffStepRepository stepRepository;
    private final TimeZoneConfig timeZoneConfig;

    @Transactional(readOnly = true)
    public List<TariffCatalogDto.TableOption> loadCatalog() {
        List<TariffTable> tables = tableRepository.findAllByOrderByNameAsc();
        List<TariffCatalogDto.TableOption> result = new ArrayList<>(tables.size());

        for (TariffTable table : tables) {
            List<TariffEntry> entries = entryRepository.findByTableIdOrderBySortOrderAscPayGroupAsc(table.getId());
            List<TariffCatalogDto.EntryOption> entryOptions = new ArrayList<>(entries.size());
            for (TariffEntry entry : entries) {
                List<TariffStep> steps = stepRepository.findByEntryIdOrderBySortOrderAscEffectiveDateAsc(entry.getId());
                Map<String, BigDecimal> latestByStep = new LinkedHashMap<>();
                for (TariffStep s : steps) {
                    latestByStep.put(s.getStep(), s.getAmount());
                }
                List<TariffCatalogDto.StepOption> stepOptions = latestByStep.entrySet().stream()
                        .map(e -> new TariffCatalogDto.StepOption(e.getKey(), e.getValue()))
                        .toList();
                entryOptions.add(new TariffCatalogDto.EntryOption(entry.getId(), entry.getPayGroup(), stepOptions));
            }
            result.add(new TariffCatalogDto.TableOption(
                    table.getId(),
                    table.getTableCode(),
                    table.getProfile(),
                    table.getName(),
                    table.getRegion(),
                    entryOptions));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public TariffCatalogDto.SelectedTariff resolveSelection(UUID tableId, UUID entryId, String step) {
        TariffTable table = tableRepository.findById(tableId)
                .orElseThrow(() -> new SalaryComparisonException("Tariff table not found."));
        TariffEntry entry = entryRepository.findByIdAndTableId(entryId, table.getId())
                .orElseThrow(() -> new SalaryComparisonException("Tariff pay group not found in selected table."));
        if (step == null || step.isBlank()) {
            throw new SalaryComparisonException("Tariff step is required.");
        }
        String normalizedStep = step.trim();
        List<TariffStep> points = stepRepository.findByEntryIdAndStepOrderByEffectiveDateAsc(
                entry.getId(), normalizedStep);
        if (points.isEmpty()) {
            throw new SalaryComparisonException(
                    "Tariff step '" + normalizedStep + "' is not available for " + entry.getPayGroup() + ".");
        }
        return new TariffCatalogDto.SelectedTariff(table, entry, normalizedStep, points);
    }

    @Transactional
    public int importNormalizedCsvs(InputStream tablesStream, InputStream stepsStream) throws IOException {
        OffsetDateTime now = OffsetDateTime.now(timeZoneConfig.getZoneId());
        Map<String, TariffTable> tablesByCode = new LinkedHashMap<>();

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(tablesStream, StandardCharsets.UTF_8))) {
            String header = reader.readLine();
            if (header == null) {
                throw new IllegalArgumentException("tariff-tables.csv is empty");
            }
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                List<String> cols = splitCsvLine(line);
                if (cols.size() < 11) {
                    continue;
                }
                String code = cols.get(0).trim();
                TariffTable table = tableRepository.findByTableCode(code).orElseGet(() -> {
                    TariffTable t = new TariffTable();
                    t.setTableCode(code);
                    t.setCreatedAt(now);
                    return t;
                });
                table.setProfile(cols.get(1).trim());
                table.setName(cols.get(2).trim());
                table.setRegion(cols.get(3).trim());
                table.setCountryCode(cols.get(4).trim().toUpperCase(Locale.ROOT));
                table.setCurrency(cols.get(5).trim().toUpperCase(Locale.ROOT));
                table.setSalaryPeriod(SalaryPeriod.valueOf(cols.get(6).trim().toUpperCase(Locale.ROOT)));
                table.setAdditionalCompensationType(
                        AdditionalCompensationType.valueOf(cols.get(7).trim().toUpperCase(Locale.ROOT)));
                table.setAdditionalCompensationValue(
                        new BigDecimal(cols.get(8).trim()).setScale(2, RoundingMode.HALF_UP));
                String addLabel = cols.get(9).trim();
                table.setAdditionalCompensationLabel(addLabel.isEmpty() ? null : addLabel);
                String source = cols.get(10).trim();
                table.setSource(source.isEmpty() ? null : source);
                table.setUpdatedAt(now);
                tablesByCode.put(code, tableRepository.save(table));
            }
        }

        int stepCount = 0;
        Map<String, TariffEntry> entryCache = new LinkedHashMap<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stepsStream, StandardCharsets.UTF_8))) {
            String header = reader.readLine();
            if (header == null) {
                throw new IllegalArgumentException("tariff-steps.csv is empty");
            }
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                List<String> cols = splitCsvLine(line);
                if (cols.size() < 8) {
                    continue;
                }
                String tableCode = cols.get(0).trim();
                TariffTable table = tablesByCode.get(tableCode);
                if (table == null) {
                    continue;
                }
                String payGroup = cols.get(1).trim();
                int groupSort = Integer.parseInt(cols.get(2).trim());
                String stepLabel = cols.get(3).trim();
                int stepSort = Integer.parseInt(cols.get(4).trim());
                LocalDate effectiveDate = LocalDate.parse(cols.get(5).trim());
                String validUntilRaw = cols.get(6).trim();
                LocalDate validUntil = validUntilRaw.isEmpty() ? null : LocalDate.parse(validUntilRaw);
                BigDecimal amount = new BigDecimal(cols.get(7).trim()).setScale(2, RoundingMode.HALF_UP);

                String entryKey = tableCode + "::" + payGroup;
                TariffEntry entry = entryCache.computeIfAbsent(entryKey, k -> {
                    TariffEntry e = entryRepository.findByTableIdAndPayGroup(table.getId(), payGroup)
                            .orElseGet(() -> {
                                TariffEntry created = new TariffEntry();
                                created.setTable(table);
                                created.setPayGroup(payGroup);
                                return created;
                            });
                    e.setSortOrder(groupSort);
                    return entryRepository.save(e);
                });

                TariffStep stepEntity = stepRepository
                        .findByEntryIdAndStepAndEffectiveDate(entry.getId(), stepLabel, effectiveDate)
                        .orElseGet(() -> {
                            TariffStep created = new TariffStep();
                            created.setEntry(entry);
                            created.setStep(stepLabel);
                            created.setEffectiveDate(effectiveDate);
                            return created;
                        });
                stepEntity.setSortOrder(stepSort);
                stepEntity.setValidUntil(validUntil);
                stepEntity.setAmount(amount);
                stepRepository.save(stepEntity);
                stepCount++;
            }
        }
        return stepCount;
    }

    private List<String> splitCsvLine(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        current.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    current.append(ch);
                }
            } else {
                if (ch == '"') {
                    inQuotes = true;
                } else if (ch == ',') {
                    fields.add(current.toString());
                    current.setLength(0);
                } else {
                    current.append(ch);
                }
            }
        }
        fields.add(current.toString());
        return fields;
    }
}
