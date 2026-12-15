package de.oberamsystems.vpimon.comparison;

import de.oberamsystems.vpimon.calculator.SalaryPeriod;
import de.oberamsystems.vpimon.config.TimeZoneConfig;
import de.oberamsystems.vpimon.config.VpiProperties;
import de.oberamsystems.vpimon.user.AppUser;
import de.oberamsystems.vpimon.user.AppUserRepository;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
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
public class SalaryProfileCsvService {

    public static final String HEADER =
            "profile_code,profile_kind,name,description,source_note,country_code,"
                    + "additional_compensation_type,additional_compensation_value,additional_compensation_label,"
                    + "effective_date,amount,salary_period,note,"
                    + "start_year,starting_amount,annual_increase_pct";

    private static final int COLUMN_COUNT = 16;
    private static final BigDecimal MAX_INCREASE_PCT = new BigDecimal("500.00");

    private final SalaryProfileRepository profileRepository;
    private final SalaryProfilePointRepository pointRepository;
    private final AppUserRepository appUserRepository;
    private final VpiProperties vpiProperties;
    private final TimeZoneConfig timeZoneConfig;

    @Transactional(readOnly = true)
    public String exportProfilesCsv(UUID userId, UUID optionalProfileId) {
        List<SalaryProfile> profiles;
        if (optionalProfileId != null) {
            SalaryProfile visible = profileRepository.findVisibleByIdForUser(optionalProfileId, userId)
                    .orElseThrow(() -> new SalaryComparisonException("Salary profile not found."));
            profiles = List.of(visible);
        } else {
            profiles = profileRepository.findByScopeAndUserIdOrderByNameAscCreatedAtAsc(
                    ProfileScope.USER_DEFINED, userId);
        }

        StringBuilder sb = new StringBuilder();
        sb.append(HEADER).append('\n');
        for (SalaryProfile profile : profiles) {
            if (profile instanceof ScheduleSalaryProfile schedule) {
                List<SalaryProfilePoint> points = pointRepository.findByProfileIdOrderByEffectiveDateAsc(schedule.getId());
                String groupKey = schedule.getCode() != null ? schedule.getCode() : schedule.getName();
                for (SalaryProfilePoint point : points) {
                    appendCommonPrefix(sb, groupKey, "SCHEDULE", schedule, schedule.getSourceNote());
                    sb.append(point.getEffectiveDate()).append(',');
                    sb.append(point.getAmount().toPlainString()).append(',');
                    sb.append(point.getSalaryPeriod().name()).append(',');
                    sb.append(escapeCsvField(neutralizeFormula(point.getNote()))).append(',');
                    sb.append(",,\n");
                }
            } else if (profile instanceof FormulaSalaryProfile formula) {
                appendCommonPrefix(sb, "", "FORMULA", formula, "");
                sb.append(",,").append(formula.getSalaryPeriod().name()).append(',');
                sb.append(',');
                sb.append(formula.getStartYear()).append(',');
                sb.append(formula.getStartingAmount().toPlainString()).append(',');
                sb.append(formula.getAnnualIncreasePct().toPlainString()).append('\n');
            }
        }
        return sb.toString();
    }

    @Transactional
    public int importSystemWideCsv(InputStream inputStream) {
        List<ParsedProfileGroup> groups = parseCsv(inputStream, true);
        OffsetDateTime now = OffsetDateTime.now(timeZoneConfig.getZoneId());
        int count = 0;

        for (ParsedProfileGroup group : groups) {
            if ("SCHEDULE".equals(group.profileKind)) {
                upsertSystemScheduleProfile(group, now);
            } else {
                upsertSystemFormulaProfile(group, now);
            }
            count++;
        }
        return count;
    }

    @Transactional
    public int importUserProfilesCsv(UUID userId, InputStream inputStream) {
        AppUser user = appUserRepository.findById(userId)
                .orElseThrow(() -> new SalaryComparisonException("User account not found."));
        List<ParsedProfileGroup> groups = parseCsv(inputStream, false);
        OffsetDateTime now = OffsetDateTime.now(timeZoneConfig.getZoneId());
        int count = 0;

        for (ParsedProfileGroup group : groups) {
            if ("SCHEDULE".equals(group.profileKind)) {
                ScheduleSalaryProfile profile = new ScheduleSalaryProfile();
                populateCommonFields(profile, group, ProfileScope.USER_DEFINED, user, null, now);
                profile.setSourceNote(group.sourceNote);
                for (ParsedPoint p : group.points) {
                    SalaryProfilePoint point = new SalaryProfilePoint();
                    point.setProfile(profile);
                    point.setEffectiveDate(p.effectiveDate);
                    point.setAmount(p.amount);
                    point.setSalaryPeriod(p.salaryPeriod);
                    point.setNote(p.note);
                    profile.getPoints().add(point);
                }
                profileRepository.save(profile);
            } else {
                FormulaSalaryProfile profile = new FormulaSalaryProfile();
                populateCommonFields(profile, group, ProfileScope.USER_DEFINED, user, null, now);
                profile.setStartYear(group.startYear);
                profile.setStartingAmount(group.startingAmount);
                profile.setSalaryPeriod(group.formulaPeriod);
                profile.setAnnualIncreasePct(group.annualIncreasePct);
                profileRepository.save(profile);
            }
            count++;
        }
        return count;
    }

    private void upsertSystemScheduleProfile(ParsedProfileGroup group, OffsetDateTime now) {
        SalaryProfile existing = profileRepository.findByCode(group.profileCode).orElse(null);
        ScheduleSalaryProfile profile;
        if (existing == null) {
            profile = new ScheduleSalaryProfile();
            profile.setCreatedAt(now);
        } else if (existing instanceof ScheduleSalaryProfile schedule) {
            profile = schedule;
        } else {
            throw new SalaryComparisonException(
                    "Profile code '" + group.profileCode + "' already exists with a different profile_kind.");
        }

        populateCommonFields(profile, group, ProfileScope.SYSTEM_WIDE, null, group.profileCode, now);
        profile.setSourceNote(group.sourceNote);

        Map<LocalDate, SalaryProfilePoint> existingByDate = new LinkedHashMap<>();
        for (SalaryProfilePoint pt : profile.getPoints()) {
            existingByDate.put(pt.getEffectiveDate(), pt);
        }

        List<SalaryProfilePoint> updatedPoints = new ArrayList<>(group.points.size());
        for (ParsedPoint parsed : group.points) {
            SalaryProfilePoint point = existingByDate.remove(parsed.effectiveDate);
            if (point == null) {
                point = new SalaryProfilePoint();
                point.setProfile(profile);
                point.setEffectiveDate(parsed.effectiveDate);
            }
            point.setAmount(parsed.amount);
            point.setSalaryPeriod(parsed.salaryPeriod);
            point.setNote(parsed.note);
            updatedPoints.add(point);
        }
        profile.getPoints().clear();
        profile.getPoints().addAll(updatedPoints);
        profileRepository.save(profile);
    }

    private void upsertSystemFormulaProfile(ParsedProfileGroup group, OffsetDateTime now) {
        SalaryProfile existing = profileRepository.findByCode(group.profileCode).orElse(null);
        FormulaSalaryProfile profile;
        if (existing == null) {
            profile = new FormulaSalaryProfile();
            profile.setCreatedAt(now);
        } else if (existing instanceof FormulaSalaryProfile formula) {
            profile = formula;
        } else {
            throw new SalaryComparisonException(
                    "Profile code '" + group.profileCode + "' already exists with a different profile_kind.");
        }

        populateCommonFields(profile, group, ProfileScope.SYSTEM_WIDE, null, group.profileCode, now);
        profile.setStartYear(group.startYear);
        profile.setStartingAmount(group.startingAmount);
        profile.setSalaryPeriod(group.formulaPeriod);
        profile.setAnnualIncreasePct(group.annualIncreasePct);
        profileRepository.save(profile);
    }

    private void populateCommonFields(
            SalaryProfile profile,
            ParsedProfileGroup group,
            ProfileScope scope,
            AppUser owner,
            String code,
            OffsetDateTime now) {
        profile.setScope(scope);
        profile.setUser(owner);
        profile.setCode(code);
        profile.setCountryCode(group.countryCode);
        profile.setName(group.name);
        profile.setDescription(group.description);
        profile.setAdditionalCompensationType(group.additionalCompensationType);
        profile.setAdditionalCompensationValue(group.additionalCompensationValue);
        profile.setAdditionalCompensationLabel(group.additionalCompensationLabel);
        if (profile.getCreatedAt() == null) {
            profile.setCreatedAt(now);
        }
        profile.setUpdatedAt(now);
    }

    private List<ParsedProfileGroup> parseCsv(InputStream inputStream, boolean systemWide) {
        Map<String, ParsedProfileGroup> groupsByKey = new LinkedHashMap<>();
        int formulaRowIndex = 0;

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            String headerLine = reader.readLine();
            if (headerLine == null) {
                throw new SalaryComparisonException("CSV file is empty.");
            }
            headerLine = stripBom(headerLine).trim();
            if (!HEADER.equalsIgnoreCase(headerLine)) {
                throw new SalaryComparisonException("Invalid CSV header. Expected: " + HEADER);
            }

            String line;
            int lineNumber = 1;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (line.isBlank()) {
                    continue;
                }
                List<String> fields = splitCsvLine(line, lineNumber);
                if (fields.size() != COLUMN_COUNT) {
                    throw new SalaryComparisonException(
                            "Line " + lineNumber + ": expected " + COLUMN_COUNT + " columns but found " + fields.size() + ".");
                }

                String profileCode = trimToNull(fields.get(0));
                String profileKind = fields.get(1).trim().toUpperCase(Locale.ROOT);
                String name = trimToNull(fields.get(2));
                String description = trimToNull(fields.get(3));
                String sourceNote = trimToNull(fields.get(4));
                String rawCountry = trimToNull(fields.get(5));
                String countryCode = rawCountry == null
                        ? vpiProperties.getDefaultCountryCode()
                        : rawCountry.toUpperCase(Locale.ROOT);
                if (!countryCode.matches("^[A-Z]{2}$")) {
                    throw new SalaryComparisonException(
                            "Line " + lineNumber + ": invalid country_code '" + countryCode + "'.");
                }
                if (name == null || name.length() > 100) {
                    throw new SalaryComparisonException(
                            "Line " + lineNumber + ": profile name is required and must be at most 100 characters.");
                }
                if (systemWide && profileCode == null) {
                    throw new SalaryComparisonException(
                            "Line " + lineNumber + ": profile_code is required for system-wide profiles.");
                }

                AdditionalCompensationType addType = parseAdditionalType(fields.get(6).trim(), lineNumber);
                BigDecimal parsedAddValue =
                        parseNonNegativeDecimal(fields.get(7).trim(), "additional_compensation_value", lineNumber);
                BigDecimal addValue = addType == AdditionalCompensationType.NONE
                        ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                        : parsedAddValue;
                String addLabel = trimToNull(fields.get(8));

                if ("SCHEDULE".equals(profileKind)) {
                    LocalDate effectiveDate = parseDate(fields.get(9).trim(), lineNumber);
                    BigDecimal amount = parsePositiveDecimal(fields.get(10).trim(), "amount", lineNumber);
                    SalaryPeriod period = parsePeriod(fields.get(11).trim(), lineNumber);
                    String note = trimToNull(fields.get(12));

                    String groupKey = "SCHEDULE:" + (profileCode != null ? profileCode : name);
                    ParsedProfileGroup group = groupsByKey.computeIfAbsent(groupKey, k -> new ParsedProfileGroup(
                            profileCode, "SCHEDULE", name, description, sourceNote, countryCode,
                            addType, addValue, addLabel));
                    for (ParsedPoint existingPoint : group.points) {
                        if (existingPoint.effectiveDate.equals(effectiveDate)) {
                            throw new SalaryComparisonException(
                                    "Line " + lineNumber + ": duplicate effective_date '" + effectiveDate
                                            + "' for profile '" + name + "'.");
                        }
                    }
                    group.points.add(new ParsedPoint(effectiveDate, amount, period, note));
                } else if ("FORMULA".equals(profileKind)) {
                    SalaryPeriod period = parsePeriod(fields.get(11).trim(), lineNumber);
                    int startYear = parseYear(fields.get(13).trim(), lineNumber);
                    BigDecimal startingAmount = parsePositiveDecimal(fields.get(14).trim(), "starting_amount", lineNumber);
                    BigDecimal increasePct = parseIncreasePct(fields.get(15).trim(), lineNumber);

                    String groupKey = "FORMULA:" + (profileCode != null ? profileCode : (++formulaRowIndex + ":" + name));
                    if (groupsByKey.containsKey(groupKey)) {
                        throw new SalaryComparisonException(
                                "Line " + lineNumber + ": duplicate FORMULA profile '" + name + "'.");
                    }
                    ParsedProfileGroup group = new ParsedProfileGroup(
                            profileCode, "FORMULA", name, description, sourceNote, countryCode,
                            addType, addValue, addLabel);
                    group.startYear = startYear;
                    group.startingAmount = startingAmount;
                    group.formulaPeriod = period;
                    group.annualIncreasePct = increasePct;
                    groupsByKey.put(groupKey, group);
                } else {
                    throw new SalaryComparisonException(
                            "Line " + lineNumber + ": invalid profile_kind '" + profileKind + "' (expected SCHEDULE or FORMULA).");
                }
            }
        } catch (IOException ex) {
            throw new SalaryComparisonException("Failed to read salary profiles CSV.", ex);
        }

        if (groupsByKey.isEmpty()) {
            throw new SalaryComparisonException("CSV file contained no salary profiles.");
        }
        return new ArrayList<>(groupsByKey.values());
    }

    private void appendCommonPrefix(
            StringBuilder sb,
            String profileCode,
            String profileKind,
            SalaryProfile profile,
            String sourceNote) {
        sb.append(escapeCsvField(neutralizeFormula(profileCode))).append(',');
        sb.append(profileKind).append(',');
        sb.append(escapeCsvField(neutralizeFormula(profile.getName()))).append(',');
        sb.append(escapeCsvField(neutralizeFormula(profile.getDescription()))).append(',');
        sb.append(escapeCsvField(neutralizeFormula(sourceNote))).append(',');
        sb.append(profile.getCountryCode()).append(',');
        sb.append(profile.getAdditionalCompensationType().name()).append(',');
        sb.append(profile.getAdditionalCompensationValue().toPlainString()).append(',');
        sb.append(escapeCsvField(neutralizeFormula(profile.getAdditionalCompensationLabel()))).append(',');
    }

    private AdditionalCompensationType parseAdditionalType(String raw, int lineNumber) {
        if (raw.isEmpty()) {
            return AdditionalCompensationType.NONE;
        }
        try {
            return AdditionalCompensationType.valueOf(raw.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new SalaryComparisonException(
                    "Line " + lineNumber + ": invalid additional_compensation_type '" + raw + "'.");
        }
    }

    private LocalDate parseDate(String raw, int lineNumber) {
        try {
            return LocalDate.parse(raw);
        } catch (DateTimeParseException ex) {
            throw new SalaryComparisonException(
                    "Line " + lineNumber + ": invalid effective_date '" + raw + "' (expected yyyy-MM-dd).");
        }
    }

    private int parseYear(String raw, int lineNumber) {
        try {
            int year = Integer.parseInt(raw);
            if (year < 1900 || year > 2200) {
                throw new SalaryComparisonException(
                        "Line " + lineNumber + ": start_year must be between 1900 and 2200.");
            }
            return year;
        } catch (NumberFormatException ex) {
            throw new SalaryComparisonException("Line " + lineNumber + ": invalid start_year '" + raw + "'.");
        }
    }

    private SalaryPeriod parsePeriod(String raw, int lineNumber) {
        try {
            return SalaryPeriod.valueOf(raw.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new SalaryComparisonException(
                    "Line " + lineNumber + ": invalid salary_period '" + raw + "' (expected ANNUAL or MONTHLY).");
        }
    }

    private BigDecimal parsePositiveDecimal(String raw, String field, int lineNumber) {
        BigDecimal value = parseDecimal(raw, field, lineNumber);
        if (value.compareTo(BigDecimal.ZERO) <= 0) {
            throw new SalaryComparisonException("Line " + lineNumber + ": " + field + " must be greater than zero.");
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal parseNonNegativeDecimal(String raw, String field, int lineNumber) {
        if (raw.isEmpty()) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal value = parseDecimal(raw, field, lineNumber);
        if (value.compareTo(BigDecimal.ZERO) < 0) {
            throw new SalaryComparisonException("Line " + lineNumber + ": " + field + " cannot be negative.");
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal parseIncreasePct(String raw, int lineNumber) {
        BigDecimal value = parseNonNegativeDecimal(raw, "annual_increase_pct", lineNumber);
        if (value.compareTo(MAX_INCREASE_PCT) > 0) {
            throw new SalaryComparisonException(
                    "Line " + lineNumber + ": annual_increase_pct cannot exceed 500%.");
        }
        return value;
    }

    private BigDecimal parseDecimal(String raw, String field, int lineNumber) {
        if (raw.isEmpty() || raw.contains(",")) {
            throw new SalaryComparisonException(
                    "Line " + lineNumber + ": invalid " + field + " '" + raw + "' (use standard decimal point).");
        }
        try {
            BigDecimal val = new BigDecimal(raw);
            if (val.stripTrailingZeros().scale() > 2) {
                throw new SalaryComparisonException(
                        "Line " + lineNumber + ": " + field + " must have at most 2 decimal places.");
            }
            return val;
        } catch (NumberFormatException ex) {
            throw new SalaryComparisonException("Line " + lineNumber + ": invalid " + field + " '" + raw + "'.");
        }
    }

    private String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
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
        List<String> fields = new ArrayList<>(COLUMN_COUNT);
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
            throw new SalaryComparisonException("Line " + lineNumber + ": unterminated quoted field.");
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

    private static final class ParsedProfileGroup {
        final String profileCode;
        final String profileKind;
        final String name;
        final String description;
        final String sourceNote;
        final String countryCode;
        final AdditionalCompensationType additionalCompensationType;
        final BigDecimal additionalCompensationValue;
        final String additionalCompensationLabel;
        final List<ParsedPoint> points = new ArrayList<>();
        Integer startYear;
        BigDecimal startingAmount;
        SalaryPeriod formulaPeriod;
        BigDecimal annualIncreasePct;

        ParsedProfileGroup(
                String profileCode,
                String profileKind,
                String name,
                String description,
                String sourceNote,
                String countryCode,
                AdditionalCompensationType additionalCompensationType,
                BigDecimal additionalCompensationValue,
                String additionalCompensationLabel) {
            this.profileCode = profileCode;
            this.profileKind = profileKind;
            this.name = name;
            this.description = description;
            this.sourceNote = sourceNote;
            this.countryCode = countryCode;
            this.additionalCompensationType = additionalCompensationType;
            this.additionalCompensationValue = additionalCompensationValue;
            this.additionalCompensationLabel = additionalCompensationLabel;
        }
    }

    private record ParsedPoint(
            LocalDate effectiveDate,
            BigDecimal amount,
            SalaryPeriod salaryPeriod,
            String note) {}
}
