package de.oberamsystems.vpimon.vpi;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class VpiCsvParser {

    private static final String EXPECTED_HEADER = "year,month,vpi,bym";

    private static final Map<String, Short> GERMAN_MONTHS = Map.ofEntries(
            Map.entry("januar", (short) 1),
            Map.entry("februar", (short) 2),
            Map.entry("märz", (short) 3),
            Map.entry("april", (short) 4),
            Map.entry("mai", (short) 5),
            Map.entry("juni", (short) 6),
            Map.entry("juli", (short) 7),
            Map.entry("august", (short) 8),
            Map.entry("september", (short) 9),
            Map.entry("oktober", (short) 10),
            Map.entry("november", (short) 11),
            Map.entry("dezember", (short) 12));

    public List<VpiCsvRow> parse(InputStream inputStream) {
        List<VpiCsvRow> rows = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            String headerLine = reader.readLine();
            if (headerLine == null) {
                throw new VpiCsvParseException("CSV input is empty");
            }
            headerLine = stripBom(headerLine).trim();
            if (!EXPECTED_HEADER.equalsIgnoreCase(headerLine)) {
                throw new VpiCsvParseException(
                        "Invalid CSV header: expected '" + EXPECTED_HEADER + "' but found '" + headerLine + "'");
            }

            String line;
            int lineNumber = 1;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (line.isBlank()) {
                    continue;
                }
                rows.add(parseRow(line, lineNumber));
            }
        } catch (IOException ex) {
            throw new VpiCsvParseException("Failed to read VPI CSV stream", ex);
        }
        return rows;
    }

    private VpiCsvRow parseRow(String line, int lineNumber) {
        List<String> fields = splitCsvLine(line, lineNumber);
        if (fields.size() != 4) {
            throw new VpiCsvParseException(
                    "Line " + lineNumber + ": expected 4 columns but found " + fields.size());
        }

        int year = parseYear(fields.get(0).trim(), lineNumber);
        short month = parseMonth(fields.get(1).trim(), lineNumber);
        BigDecimal vpiValue = parseVpiValue(fields.get(2).trim(), lineNumber);
        BigDecimal momChangePct = parseMomChangePct(fields.get(3).trim(), lineNumber);

        return new VpiCsvRow(year, month, vpiValue, momChangePct);
    }

    private int parseYear(String raw, int lineNumber) {
        try {
            int year = Integer.parseInt(raw);
            if (year < 1900 || year > 2200) {
                throw new VpiCsvParseException("Line " + lineNumber + ": year out of range: " + year);
            }
            return year;
        } catch (NumberFormatException ex) {
            throw new VpiCsvParseException("Line " + lineNumber + ": invalid year '" + raw + "'", ex);
        }
    }

    private short parseMonth(String raw, int lineNumber) {
        Short month = GERMAN_MONTHS.get(raw.toLowerCase(Locale.GERMAN));
        if (month == null) {
            throw new VpiCsvParseException("Line " + lineNumber + ": unknown German month '" + raw + "'");
        }
        return month;
    }

    private BigDecimal parseVpiValue(String raw, int lineNumber) {
        if ("...".equals(raw)) {
            return null;
        }
        return parseGermanDecimal(raw, "vpi", lineNumber);
    }

    private BigDecimal parseMomChangePct(String raw, int lineNumber) {
        if (".".equals(raw) || "...".equals(raw)) {
            return null;
        }
        if ("-".equals(raw)) {
            return BigDecimal.ZERO.setScale(1);
        }
        return parseGermanDecimal(raw, "bym", lineNumber);
    }

    private BigDecimal parseGermanDecimal(String raw, String fieldName, int lineNumber) {
        if (raw.isEmpty()) {
            throw new VpiCsvParseException("Line " + lineNumber + ": empty " + fieldName + " value");
        }
        try {
            return new BigDecimal(raw.replace(',', '.'));
        } catch (NumberFormatException ex) {
            throw new VpiCsvParseException(
                    "Line " + lineNumber + ": invalid decimal for " + fieldName + " '" + raw + "'", ex);
        }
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
            throw new VpiCsvParseException("Line " + lineNumber + ": unterminated quoted field");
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
