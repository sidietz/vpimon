package de.oberamsystems.vpimon.vpi;

import de.oberamsystems.vpimon.config.TimeZoneConfig;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class VpiImportService {

    private static final Pattern ISO_COUNTRY_CODE = Pattern.compile("^[A-Z]{2}$");

    private final VpiCsvParser csvParser;
    private final VpiEntryRepository repository;
    private final TimeZoneConfig timeZoneConfig;

    private record YearMonthKey(int year, short month) {
    }

    @Transactional
    public VpiImportResult importCsv(InputStream inputStream, String countryCode) {
        validateCountryCode(countryCode);
        List<VpiCsvRow> parsedRows = csvParser.parse(inputStream);

        Map<YearMonthKey, VpiEntry> existingByKey = new HashMap<>();
        for (VpiEntry existing : repository.findByCountryCode(countryCode)) {
            existingByKey.put(new YearMonthKey(existing.getYear(), existing.getMonth()), existing);
        }

        OffsetDateTime now = OffsetDateTime.now(timeZoneConfig.getZoneId());
        List<VpiEntry> toSave = new ArrayList<>();
        int inserted = 0;
        int updated = 0;
        int unchanged = 0;

        for (VpiCsvRow row : parsedRows) {
            YearMonthKey key = new YearMonthKey(row.year(), row.month());
            VpiEntry existing = existingByKey.get(key);
            if (existing == null) {
                VpiEntry created = new VpiEntry();
                created.setCountryCode(countryCode);
                created.setYear(row.year());
                created.setMonth(row.month());
                created.setVpiValue(row.vpiValue());
                created.setMomChangePct(row.momChangePct());
                created.setUpdatedAt(now);
                existingByKey.put(key, created);
                toSave.add(created);
                inserted++;
            } else if (!decimalsEqual(existing.getVpiValue(), row.vpiValue())
                    || !decimalsEqual(existing.getMomChangePct(), row.momChangePct())) {
                existing.setVpiValue(row.vpiValue());
                existing.setMomChangePct(row.momChangePct());
                existing.setUpdatedAt(now);
                toSave.add(existing);
                updated++;
            } else {
                unchanged++;
            }
        }

        if (!toSave.isEmpty()) {
            repository.saveAll(toSave);
        }

        return new VpiImportResult(countryCode, inserted, updated, unchanged, parsedRows.size());
    }

    private void validateCountryCode(String countryCode) {
        if (countryCode == null || !ISO_COUNTRY_CODE.matcher(countryCode).matches()) {
            throw new IllegalArgumentException(
                    "Invalid ISO 3166-1 alpha-2 country code: '" + countryCode + "'");
        }
    }

    private boolean decimalsEqual(BigDecimal a, BigDecimal b) {
        if (a == null && b == null) {
            return true;
        }
        if (a == null || b == null) {
            return false;
        }
        return a.compareTo(b) == 0;
    }
}
