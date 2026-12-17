package de.oberamsystems.vpimon.web;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Month;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;

@Component("localeFormat")
@RequiredArgsConstructor
public class LocaleNumberParser {

    private final MessageSource messageSource;

    public boolean isGerman(Locale locale) {
        return locale == null || "de".equalsIgnoreCase(locale.getLanguage());
    }

    /**
     * Parses a decimal number strictly matching the active locale's decimal separator
     * (',' in German, '.' in English) or an integer with no decimal separator at all.
     * Grouping/thousands separators and mismatched decimal separators are rejected.
     */
    public <E extends RuntimeException> BigDecimal parseDecimal(
            String raw,
            Locale locale,
            String fieldLabel,
            Function<String, E> exceptionFactory) {
        if (raw == null || raw.isBlank()) {
            throw exceptionFactory.apply(messageSource.getMessage(
                    "validation.number.required", new Object[]{fieldLabel}, locale));
        }
        String trimmed = raw.trim();
        boolean german = isGerman(locale);

        if (german) {
            if (trimmed.contains(".")) {
                throw exceptionFactory.apply(messageSource.getMessage(
                        "validation.number.separator.de", new Object[]{fieldLabel}, locale));
            }
            if (!trimmed.matches("^[+-]?\\d+(,\\d+)?$")) {
                throw exceptionFactory.apply(messageSource.getMessage(
                        "validation.number.invalid.de", new Object[]{fieldLabel}, locale));
            }
            return new BigDecimal(trimmed.replace(',', '.'));
        } else {
            if (trimmed.contains(",")) {
                throw exceptionFactory.apply(messageSource.getMessage(
                        "validation.number.separator.en", new Object[]{fieldLabel}, locale));
            }
            if (!trimmed.matches("^[+-]?\\d+(\\.\\d+)?$")) {
                throw exceptionFactory.apply(messageSource.getMessage(
                        "validation.number.invalid.en", new Object[]{fieldLabel}, locale));
            }
            return new BigDecimal(trimmed);
        }
    }

    public String formatInputDecimal(BigDecimal value, Locale locale) {
        if (value == null) {
            return "";
        }
        String plain = value.toPlainString();
        return isGerman(locale) ? plain.replace('.', ',') : plain;
    }

    public String currency(BigDecimal value, Locale locale) {
        if (value == null) {
            return "—";
        }
        return decimal(value, locale) + " €";
    }

    public String signedCurrency(BigDecimal value, Locale locale) {
        if (value == null) {
            return "—";
        }
        String prefix = value.signum() > 0 ? "+" : "";
        return prefix + decimal(value, locale) + " €";
    }

    public String dm(BigDecimal value, Locale locale) {
        if (value == null) {
            return "—";
        }
        return decimal(value, locale) + " DM";
    }

    public String decimal(BigDecimal value, Locale locale) {
        if (value == null) {
            return "—";
        }
        Locale effective = isGerman(locale) ? Locale.GERMANY : Locale.US;
        DecimalFormat fmt = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(effective));
        return fmt.format(value.setScale(2, RoundingMode.HALF_UP));
    }

    public String percent(BigDecimal value, Locale locale) {
        if (value == null) {
            return "—";
        }
        return formatPercentRaw(value, locale, false);
    }

    public String signedPercent(BigDecimal value, Locale locale) {
        if (value == null) {
            return "—";
        }
        return formatPercentRaw(value, locale, true);
    }

    public String factor(BigDecimal value, Locale locale) {
        if (value == null) {
            return "—";
        }
        Locale effective = isGerman(locale) ? Locale.GERMANY : Locale.US;
        DecimalFormat fmt = new DecimalFormat("0.0000", DecimalFormatSymbols.getInstance(effective));
        return fmt.format(value) + "×";
    }

    public String monthName(Short month, Locale locale) {
        if (month == null) {
            return "";
        }
        Locale effective = isGerman(locale) ? Locale.GERMAN : Locale.ENGLISH;
        return Month.of(month).getDisplayName(TextStyle.FULL, effective);
    }

    private String formatPercentRaw(BigDecimal value, Locale locale, boolean signed) {
        Locale effective = isGerman(locale) ? Locale.GERMANY : Locale.US;
        DecimalFormat fmt = new DecimalFormat("0.00", DecimalFormatSymbols.getInstance(effective));
        String prefix = signed && value.signum() > 0 ? "+" : "";
        String suffix = isGerman(locale) ? " %" : "%";
        return prefix + fmt.format(value.setScale(2, RoundingMode.HALF_UP)) + suffix;
    }
}
