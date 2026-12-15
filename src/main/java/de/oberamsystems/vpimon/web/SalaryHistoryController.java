package de.oberamsystems.vpimon.web;

import de.oberamsystems.vpimon.calculator.SalaryPeriod;
import de.oberamsystems.vpimon.history.SalaryEntry;
import de.oberamsystems.vpimon.history.SalaryHistoryCsvService;
import de.oberamsystems.vpimon.history.SalaryHistoryException;
import de.oberamsystems.vpimon.history.SalaryHistoryService;
import de.oberamsystems.vpimon.history.SalaryProgressionReport;
import de.oberamsystems.vpimon.history.YearlyProgressionRow;
import de.oberamsystems.vpimon.security.VpimonUserDetails;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/history")
@RequiredArgsConstructor
public class SalaryHistoryController {

    private final SalaryHistoryService salaryHistoryService;
    private final SalaryHistoryCsvService csvService;
    private final LocaleNumberParser numberParser;
    private final MessageSource messageSource;

    @GetMapping
    public String showHistory(
            @AuthenticationPrincipal VpimonUserDetails principal,
            @RequestParam(name = "editId", required = false) UUID editId,
            Locale locale,
            Model model) {
        SalaryProgressionReport report = salaryHistoryService.buildProgressionReport(principal.getUserId());
        model.addAttribute("report", report);
        model.addAttribute("chartDataJson", toChartJson(report.yearlyRows()));

        if (!model.containsAttribute("entryForm")) {
            SalaryEntryForm form = new SalaryEntryForm();
            if (editId != null) {
                try {
                    SalaryEntry existing = salaryHistoryService.getOwnedEntry(principal.getUserId(), editId);
                    form.setId(existing.getId());
                    form.setEffectiveDate(existing.getEffectiveDate().toString());
                    form.setAmount(numberParser.formatInputDecimal(existing.getAmount(), locale));
                    form.setSalaryPeriod(existing.getSalaryPeriod());
                    form.setLabel(existing.getLabel());
                } catch (SalaryHistoryException ex) {
                    model.addAttribute("errorMessage", ex.getMessage());
                }
            }
            model.addAttribute("entryForm", form);
        }
        return "history";
    }

    @PostMapping
    public String createEntry(
            @AuthenticationPrincipal VpimonUserDetails principal,
            @ModelAttribute("entryForm") SalaryEntryForm form,
            Locale locale,
            RedirectAttributes redirectAttributes) {
        try {
            LocalDate effectiveDate = parseDate(form.getEffectiveDate());
            String amountLabel = messageSource.getMessage("history.amountLabel", null, locale);
            BigDecimal amount = numberParser.parseDecimal(
                    form.getAmount(), locale, amountLabel, SalaryHistoryException::new);
            SalaryPeriod period = form.getSalaryPeriod() != null ? form.getSalaryPeriod() : SalaryPeriod.ANNUAL;
            salaryHistoryService.createEntry(principal.getUserId(), effectiveDate, amount, period, form.getLabel());
            redirectAttributes.addFlashAttribute("successMessage", "Salary entry saved.");
        } catch (SalaryHistoryException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            redirectAttributes.addFlashAttribute("entryForm", form);
        }
        return "redirect:/history";
    }

    @PostMapping("/{id}")
    public String updateEntry(
            @AuthenticationPrincipal VpimonUserDetails principal,
            @PathVariable("id") UUID entryId,
            @ModelAttribute("entryForm") SalaryEntryForm form,
            Locale locale,
            RedirectAttributes redirectAttributes) {
        try {
            LocalDate effectiveDate = parseDate(form.getEffectiveDate());
            String amountLabel = messageSource.getMessage("history.amountLabel", null, locale);
            BigDecimal amount = numberParser.parseDecimal(
                    form.getAmount(), locale, amountLabel, SalaryHistoryException::new);
            SalaryPeriod period = form.getSalaryPeriod() != null ? form.getSalaryPeriod() : SalaryPeriod.ANNUAL;
            salaryHistoryService.updateEntry(
                    principal.getUserId(), entryId, effectiveDate, amount, period, form.getLabel());
            redirectAttributes.addFlashAttribute("successMessage", "Salary entry updated.");
        } catch (SalaryHistoryException ex) {
            form.setId(entryId);
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            redirectAttributes.addFlashAttribute("entryForm", form);
        }
        return "redirect:/history";
    }

    @PostMapping("/{id}/delete")
    public String deleteEntry(
            @AuthenticationPrincipal VpimonUserDetails principal,
            @PathVariable("id") UUID entryId,
            RedirectAttributes redirectAttributes) {
        try {
            salaryHistoryService.deleteEntry(principal.getUserId(), entryId);
            redirectAttributes.addFlashAttribute("successMessage", "Salary entry deleted.");
        } catch (SalaryHistoryException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/history";
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> exportCsv(@AuthenticationPrincipal VpimonUserDetails principal) {
        String csv = csvService.exportCsv(principal.getUserId());
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(new MediaType("text", "csv", StandardCharsets.UTF_8));
        headers.setContentDisposition(ContentDisposition.attachment().filename("salary-history.csv").build());
        return ResponseEntity.ok()
                .headers(headers)
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    @PostMapping("/import")
    public String importCsv(
            @AuthenticationPrincipal VpimonUserDetails principal,
            @RequestParam("file") MultipartFile file,
            RedirectAttributes redirectAttributes) {
        if (file == null || file.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Please choose a CSV file to import.");
            return "redirect:/history";
        }
        try {
            int count = csvService.importCsv(principal.getUserId(), file.getInputStream());
            redirectAttributes.addFlashAttribute(
                    "successMessage", "Imported " + count + " salary " + (count == 1 ? "entry" : "entries") + ".");
        } catch (SalaryHistoryException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        } catch (IOException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", "Failed to read the uploaded CSV file.");
        }
        return "redirect:/history";
    }

    private LocalDate parseDate(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new SalaryHistoryException("Effective date is required.");
        }
        try {
            return LocalDate.parse(raw.trim());
        } catch (DateTimeParseException ex) {
            throw new SalaryHistoryException("Please enter a valid date (yyyy-MM-dd).");
        }
    }

    private BigDecimal parseAmount(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new SalaryHistoryException("Salary amount is required.");
        }
        String trimmed = raw.trim();
        if (trimmed.contains(",")) {
            throw new SalaryHistoryException("Please use a standard decimal point (e.g., 55000 or 4583.33).");
        }
        try {
            return new BigDecimal(trimmed);
        } catch (NumberFormatException ex) {
            throw new SalaryHistoryException("Please enter a valid numeric salary amount.");
        }
    }

    private String toChartJson(List<YearlyProgressionRow> rows) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < rows.size(); i++) {
            YearlyProgressionRow row = rows.get(i);
            if (i > 0) {
                sb.append(',');
            }
            sb.append("{\"year\":").append(row.year())
                    .append(",\"nominal\":").append(row.activeNominalAnnual().toPlainString())
                    .append(",\"required\":").append(row.requiredAnnual().toPlainString())
                    .append(",\"realDiff\":").append(row.realDifferenceAnnual().toPlainString())
                    .append(",\"realDiffPct\":").append(row.realDifferencePct().toPlainString())
                    .append(",\"milestone\":").append(row.hasNewMilestone())
                    .append('}');
        }
        sb.append(']');
        return sb.toString();
    }
}
