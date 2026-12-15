package de.oberamsystems.vpimon.history;

import de.oberamsystems.vpimon.calculator.SalaryPeriod;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SalaryHistoryCsvService {

    private static final String HEADER = "effective_date,amount,salary_period,label";

    private final SalaryHistoryService salaryHistoryService;

    @Transactional(readOnly = true)
    public String exportCsv(UUID userId) {
        List<SalaryEntry> entries = salaryHistoryService.listEntries(userId);
        StringBuilder sb = new StringBuilder();
        sb.append(HEADER).append('\n');
        for (SalaryEntry entry : entries) {
            sb.append(entry.getEffectiveDate()).append(',');
            sb.append(entry.getAmount().toPlainString()).append(',');
            sb.append(entry.getSalaryPeriod().name()).append(',');
            sb.append(escapeCsvField(neutralizeFormula(entry.getLabel()))).append('\n');
        }
        return sb.toString();
    }

    @Transactional
    public int importCsv(UUID userId, InputStream inputStream) {
        int imported = 0;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            String headerLine = reader.readLine();
            if (headerLine == null) {
                throw new SalaryHistoryException("CSV file is empty.");
            }
            headerLine = stripBom(headerLine).trim();
            if (!HEADER.equalsIgnoreCase(headerLine)) {
                throw new SalaryHistoryException(
                        "Invalid CSV header. Expected: " + HEADER);
            }

            String line;
            int lineNumber = 1;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (line.isBlank()) {
                    continue;
                }
                List<String> fields = splitCsvLine(line, lineNumber);
                if (fields.size() != 4) {
                    throw new SalaryHistoryException(
                            "Line " + lineNumber + ": expected 4 columns but found " + fields.size() + ".");
                }
                LocalDate date = parseDate(fields.get(0).trim(), lineNumber);
                BigDecimal amount = parseAmount(fields.get(1).trim(), lineNumber);
                SalaryPeriod period = parsePeriod(fields.get(2).trim(), lineNumber);
                String label = fields.get(3).trim();

                salaryHistoryService.createEntry(userId, date, amount, period, label);
                imported++;
            }
        } catch (IOException ex) {
            throw new SalaryHistoryException("Failed to read uploaded CSV file.", ex);
        }
        if (imported == 0) {
            throw new SalaryHistoryException("CSV file contained no salary entries.");
        }
        return imported;
    }

    private LocalDate parseDate(String raw, int lineNumber) {
        try {
            return LocalDate.parse(raw);
        } catch (DateTimeParseException ex) {
            throw new SalaryHistoryException(
                    "Line " + lineNumber + ": invalid effective_date '" + raw + "' (expected yyyy-MM-dd).");
        }
    }

    private BigDecimal parseAmount(String raw, int lineNumber) {
        if (raw.isEmpty() || raw.contains(",")) {
            throw new SalaryHistoryException(
                    "Line " + lineNumber + ": invalid amount '" + raw + "' (use standard decimal point).");
        }
        try {
            return new BigDecimal(raw);
        } catch (NumberFormatException ex) {
            throw new SalaryHistoryException("Line " + lineNumber + ": invalid amount '" + raw + "'.");
        }
    }

    private SalaryPeriod parsePeriod(String raw, int lineNumber) {
        try {
            return SalaryPeriod.valueOf(raw.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new SalaryHistoryException(
                    "Line " + lineNumber + ": invalid salary_period '" + raw + "' (expected ANNUAL or MONTHLY).");
        }
    }

    private String neutralizeFormula(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        char first = value.charAt(0);
        if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
            return "'" + value;
        }
        return value;
    }

    private String escapeCsvField(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        boolean needsQuotes = value.indexOf(',') >= 0
                || value.indexOf('"') >= 0
                || value.indexOf('\n') >= 0
                || value.indexOf('\r') >= 0;
        if (!needsQuotes) {
            return value;
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    private List<String> splitCsvLine(String line, int lineNumber) {
        List<String> fields = new ArrayList<>(4);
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
        if (inQuotes) {
            throw new SalaryHistoryException("Line " + lineNumber + ": unterminated quoted field.");
        }
        fields.add(current.toString());
        return fields;
    }

    private String stripBom(String line) {
        if (!line.isEmpty() && line.charAt(0) == '\uFEFF') {
            return line.substring(1);
        }
        return line;
    }
}
