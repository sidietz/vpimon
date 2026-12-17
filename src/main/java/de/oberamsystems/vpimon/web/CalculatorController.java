package de.oberamsystems.vpimon.web;

import de.oberamsystems.vpimon.calculator.InflationCalculatorService;
import de.oberamsystems.vpimon.calculator.InvalidCalculationRequestException;
import de.oberamsystems.vpimon.calculator.SalaryCalculationRequest;
import de.oberamsystems.vpimon.calculator.SalaryCalculationResult;
import de.oberamsystems.vpimon.calculator.SalaryPeriod;
import de.oberamsystems.vpimon.calculator.VpiAvailableRange;
import de.oberamsystems.vpimon.calculator.VpiDataUnavailableException;
import de.oberamsystems.vpimon.config.VpiProperties;
import java.math.BigDecimal;
import java.time.Month;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;

@Controller
@RequiredArgsConstructor
public class CalculatorController {

    private static final int DEFAULT_BASE_YEAR = 2015;

    private final InflationCalculatorService calculatorService;
    private final VpiProperties vpiProperties;
    private final LocaleNumberParser numberParser;
    private final MessageSource messageSource;

    @GetMapping("/")
    public String showCalculator(
            @ModelAttribute("form") CalculatorForm form,
            Locale locale,
            Model model) {
        String countryCode = vpiProperties.getDefaultCountryCode();
        VpiAvailableRange range = calculatorService.getAvailableRange(countryCode);

        List<Integer> availableYears = buildYearsDescending(range.earliestYear(), range.latestYear());
        Map<Short, String> months = buildLocalizedMonths(locale);

        if (form.getSalaryPeriod() == null) {
            form.setSalaryPeriod(SalaryPeriod.ANNUAL);
        }

        boolean submitted = form.getSalary() != null;
        if (!submitted) {
            if (form.getBaseYear() == null) {
                form.setBaseYear(Math.max(range.earliestYear(), Math.min(DEFAULT_BASE_YEAR, range.latestYear())));
            }
            if (form.getTargetYear() == null) {
                form.setTargetYear(range.latestYear());
            }
        } else {
            if (form.getTargetYear() == null) {
                form.setTargetYear(range.latestYear());
            }
            try {
                String salaryLabel = messageSource.getMessage("calculator.salaryLabel", null, locale);
                BigDecimal parsedSalary = numberParser.parseDecimal(
                        form.getSalary(), locale, salaryLabel, InvalidCalculationRequestException::new);
                SalaryCalculationRequest request = new SalaryCalculationRequest(
                        countryCode,
                        parsedSalary,
                        form.getSalaryPeriod(),
                        form.getBaseYear(),
                        form.getBaseMonth(),
                        form.getTargetYear(),
                        form.getTargetMonth());
                SalaryCalculationResult result = calculatorService.calculate(request);
                model.addAttribute("result", result);
            } catch (InvalidCalculationRequestException | VpiDataUnavailableException ex) {
                model.addAttribute("errorMessage", ex.getMessage());
            }
        }

        String fullYearLabel = messageSource.getMessage("calculator.fullYearAvg", null, locale);
        String ytdLabel = messageSource.getMessage("calculator.ytdFullYearAvg", null, locale);
        model.addAttribute("range", range);
        model.addAttribute("availableYears", availableYears);
        model.addAttribute("months", months);
        model.addAttribute("baseMonthLabel", resolveMonthLabel(form.getBaseMonth(), months, fullYearLabel));
        model.addAttribute("targetMonthLabel", resolveMonthLabel(form.getTargetMonth(), months, ytdLabel));
        return "calculator";
    }

    private List<Integer> buildYearsDescending(int earliestYear, int latestYear) {
        List<Integer> years = new ArrayList<>(latestYear - earliestYear + 1);
        for (int year = latestYear; year >= earliestYear; year--) {
            years.add(year);
        }
        return years;
    }

    private Map<Short, String> buildLocalizedMonths(Locale locale) {
        Locale effective = numberParser.isGerman(locale) ? Locale.GERMAN : Locale.ENGLISH;
        Map<Short, String> months = new LinkedHashMap<>(12);
        for (Month month : Month.values()) {
            months.put((short) month.getValue(), month.getDisplayName(TextStyle.FULL, effective));
        }
        return months;
    }

    private String resolveMonthLabel(Short month, Map<Short, String> months, String defaultLabel) {
        if (month == null) {
            return defaultLabel;
        }
        return months.getOrDefault(month, defaultLabel);
    }
}
