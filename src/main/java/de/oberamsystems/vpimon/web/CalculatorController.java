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

    @GetMapping("/")
    public String showCalculator(
            @ModelAttribute("form") CalculatorForm form,
            Model model) {
        String countryCode = vpiProperties.getDefaultCountryCode();
        VpiAvailableRange range = calculatorService.getAvailableRange(countryCode);

        List<Integer> availableYears = buildYearsDescending(range.earliestYear(), range.latestYear());
        Map<Short, String> months = buildEnglishMonths();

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
                BigDecimal parsedSalary = parseSalaryInput(form.getSalary());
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

        model.addAttribute("range", range);
        model.addAttribute("availableYears", availableYears);
        model.addAttribute("months", months);
        model.addAttribute("baseMonthLabel", resolveMonthLabel(form.getBaseMonth(), months, "Full Year Average"));
        model.addAttribute("targetMonthLabel", resolveMonthLabel(form.getTargetMonth(), months, "Year-to-Date / Full Year Avg"));
        return "calculator";
    }

    private BigDecimal parseSalaryInput(String rawSalary) {
        if (rawSalary == null || rawSalary.isBlank()) {
            throw new InvalidCalculationRequestException("Please enter a salary amount.");
        }
        String trimmed = rawSalary.trim();
        if (trimmed.contains(",")) {
            throw new InvalidCalculationRequestException(
                    "Please use a standard decimal point (e.g., 50000 or 4166.67).");
        }
        try {
            return new BigDecimal(trimmed);
        } catch (NumberFormatException ex) {
            throw new InvalidCalculationRequestException(
                    "Please enter a valid numeric salary (e.g., 50000 or 4166.67).");
        }
    }

    private List<Integer> buildYearsDescending(int earliestYear, int latestYear) {
        List<Integer> years = new ArrayList<>(latestYear - earliestYear + 1);
        for (int year = latestYear; year >= earliestYear; year--) {
            years.add(year);
        }
        return years;
    }

    private Map<Short, String> buildEnglishMonths() {
        Map<Short, String> months = new LinkedHashMap<>(12);
        for (Month month : Month.values()) {
            months.put((short) month.getValue(), month.getDisplayName(TextStyle.FULL, Locale.ENGLISH));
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
