package de.oberamsystems.vpimon.web;

import de.oberamsystems.vpimon.calculator.SalaryPeriod;
import de.oberamsystems.vpimon.comparison.AdditionalCompensationType;
import de.oberamsystems.vpimon.comparison.FormulaSalaryProfile;
import de.oberamsystems.vpimon.comparison.SalaryComparisonException;
import de.oberamsystems.vpimon.comparison.SalaryComparisonReport;
import de.oberamsystems.vpimon.comparison.SalaryComparisonService;
import de.oberamsystems.vpimon.comparison.SalaryProfileCsvService;
import de.oberamsystems.vpimon.comparison.SalaryProfileService;
import de.oberamsystems.vpimon.comparison.YearlyComparisonRow;
import de.oberamsystems.vpimon.security.VpimonUserDetails;
import de.oberamsystems.vpimon.tariff.TariffCatalogDto;
import de.oberamsystems.vpimon.tariff.TariffService;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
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
@RequestMapping("/compare")
@RequiredArgsConstructor
public class ComparisonController {

    private final SalaryComparisonService comparisonService;
    private final SalaryProfileService profileService;
    private final SalaryProfileCsvService csvService;
    private final TariffService tariffService;
    private final LocaleNumberParser numberParser;
    private final MessageSource messageSource;

    @GetMapping
    public String showComparison(
            @AuthenticationPrincipal VpimonUserDetails principal,
            @RequestParam(name = "profileId", required = false) UUID profileId,
            @RequestParam(name = "tariffTableId", required = false) UUID tariffTableId,
            @RequestParam(name = "tariffEntryId", required = false) UUID tariffEntryId,
            @RequestParam(name = "tariffStep", required = false) String tariffStep,
            @RequestParam(name = "editProfileId", required = false) UUID editProfileId,
            Locale locale,
            Model model) {
        SalaryComparisonReport report;
        try {
            if (tariffTableId != null && tariffEntryId != null && tariffStep != null && !tariffStep.isBlank()) {
                report = comparisonService.buildTariffComparisonReport(
                        principal.getUserId(), tariffTableId, tariffEntryId, tariffStep);
            } else {
                report = comparisonService.buildComparisonReport(principal.getUserId(), profileId);
            }
        } catch (SalaryComparisonException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            report = comparisonService.buildComparisonReport(principal.getUserId(), null);
        }

        List<TariffCatalogDto.TableOption> tariffCatalog = tariffService.loadCatalog();
        TariffCatalogDto.TableOption selectedTable = resolveSelectedTable(tariffCatalog, tariffTableId);
        TariffCatalogDto.EntryOption selectedEntry = resolveSelectedEntry(selectedTable, tariffEntryId);
        TariffCatalogDto.StepOption selectedStepObj = resolveSelectedStep(selectedEntry, tariffStep);

        model.addAttribute("report", report);
        model.addAttribute("tariffCatalog", tariffCatalog);
        model.addAttribute("tariffCatalogJson", toTariffCatalogJson(tariffCatalog));
        model.addAttribute("selectedTariffTable", selectedTable);
        model.addAttribute("selectedTariffEntry", selectedEntry);
        model.addAttribute("selectedTariffStep", selectedStepObj);
        model.addAttribute("chartDataJson", toChartJson(report.yearlyRows()));
        model.addAttribute("additionalCompTypes", AdditionalCompensationType.values());

        if (!model.containsAttribute("profileForm")) {
            UserProfileForm form = new UserProfileForm();
            form.setAnnualIncreasePct(numberParser.formatInputDecimal(new BigDecimal("2.50"), locale));
            form.setAdditionalCompensationValue(numberParser.formatInputDecimal(new BigDecimal("1.00"), locale));
            form.setAdditionalCompensationLabel(
                    numberParser.isGerman(locale) ? "13. Monatsgehalt" : "13th month salary");
            if (editProfileId != null) {
                try {
                    FormulaSalaryProfile existing =
                            profileService.getOwnedFormulaProfile(principal.getUserId(), editProfileId);
                    form.setId(existing.getId());
                    form.setName(existing.getName());
                    form.setDescription(existing.getDescription());
                    form.setStartYear(existing.getStartYear());
                    form.setStartingAmount(numberParser.formatInputDecimal(existing.getStartingAmount(), locale));
                    form.setSalaryPeriod(existing.getSalaryPeriod());
                    form.setAnnualIncreasePct(numberParser.formatInputDecimal(existing.getAnnualIncreasePct(), locale));
                    form.setAdditionalCompensationType(existing.getAdditionalCompensationType());
                    form.setAdditionalCompensationValue(
                            numberParser.formatInputDecimal(existing.getAdditionalCompensationValue(), locale));
                    form.setAdditionalCompensationLabel(existing.getAdditionalCompensationLabel());
                } catch (SalaryComparisonException ex) {
                    model.addAttribute("errorMessage", ex.getMessage());
                }
            }
            model.addAttribute("profileForm", form);
        }
        return "compare";
    }

    @PostMapping("/profiles")
    public String createProfile(
            @AuthenticationPrincipal VpimonUserDetails principal,
            @ModelAttribute("profileForm") UserProfileForm form,
            Locale locale,
            RedirectAttributes redirectAttributes) {
        try {
            BigDecimal startingAmount = parseLocalizedDecimal(form.getStartingAmount(), "compare.startingSalary", locale);
            BigDecimal increasePct = parseLocalizedDecimal(form.getAnnualIncreasePct(), "compare.yearlyIncrease", locale);
            SalaryPeriod period = form.getSalaryPeriod() != null ? form.getSalaryPeriod() : SalaryPeriod.ANNUAL;
            AdditionalCompensationType addType = form.getAdditionalCompensationType() != null
                    ? form.getAdditionalCompensationType()
                    : AdditionalCompensationType.NONE;
            BigDecimal addValue = addType == AdditionalCompensationType.NONE
                    ? BigDecimal.ZERO
                    : parseLocalizedDecimal(form.getAdditionalCompensationValue(), "compare.additionalCompValue", locale);

            FormulaSalaryProfile created = profileService.createUserFormulaProfile(
                    principal.getUserId(),
                    form.getName(),
                    form.getDescription(),
                    form.getStartYear(),
                    startingAmount,
                    period,
                    increasePct,
                    addType,
                    addValue,
                    form.getAdditionalCompensationLabel());
            redirectAttributes.addFlashAttribute("successMessage", "Custom salary profile created.");
            return "redirect:/compare?profileId=" + created.getId();
        } catch (SalaryComparisonException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            redirectAttributes.addFlashAttribute("profileForm", form);
            return "redirect:/compare";
        }
    }

    @PostMapping("/profiles/{id}")
    public String updateProfile(
            @AuthenticationPrincipal VpimonUserDetails principal,
            @PathVariable("id") UUID profileId,
            @ModelAttribute("profileForm") UserProfileForm form,
            Locale locale,
            RedirectAttributes redirectAttributes) {
        try {
            BigDecimal startingAmount = parseLocalizedDecimal(form.getStartingAmount(), "compare.startingSalary", locale);
            BigDecimal increasePct = parseLocalizedDecimal(form.getAnnualIncreasePct(), "compare.yearlyIncrease", locale);
            SalaryPeriod period = form.getSalaryPeriod() != null ? form.getSalaryPeriod() : SalaryPeriod.ANNUAL;
            AdditionalCompensationType addType = form.getAdditionalCompensationType() != null
                    ? form.getAdditionalCompensationType()
                    : AdditionalCompensationType.NONE;
            BigDecimal addValue = addType == AdditionalCompensationType.NONE
                    ? BigDecimal.ZERO
                    : parseLocalizedDecimal(form.getAdditionalCompensationValue(), "compare.additionalCompValue", locale);

            profileService.updateUserFormulaProfile(
                    principal.getUserId(),
                    profileId,
                    form.getName(),
                    form.getDescription(),
                    form.getStartYear(),
                    startingAmount,
                    period,
                    increasePct,
                    addType,
                    addValue,
                    form.getAdditionalCompensationLabel());
            redirectAttributes.addFlashAttribute("successMessage", "Custom salary profile updated.");
            return "redirect:/compare?profileId=" + profileId;
        } catch (SalaryComparisonException ex) {
            form.setId(profileId);
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            redirectAttributes.addFlashAttribute("profileForm", form);
            return "redirect:/compare?profileId=" + profileId;
        }
    }

    @PostMapping("/profiles/{id}/delete")
    public String deleteProfile(
            @AuthenticationPrincipal VpimonUserDetails principal,
            @PathVariable("id") UUID profileId,
            RedirectAttributes redirectAttributes) {
        try {
            profileService.deleteUserProfile(principal.getUserId(), profileId);
            redirectAttributes.addFlashAttribute("successMessage", "Custom salary profile deleted.");
        } catch (SalaryComparisonException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/compare";
    }

    @GetMapping("/profiles/export")
    public ResponseEntity<byte[]> exportProfilesCsv(
            @AuthenticationPrincipal VpimonUserDetails principal,
            @RequestParam(name = "profileId", required = false) UUID profileId) {
        String csv = csvService.exportProfilesCsv(principal.getUserId(), profileId);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(new MediaType("text", "csv", StandardCharsets.UTF_8));
        headers.setContentDisposition(ContentDisposition.attachment().filename("salary-profiles.csv").build());
        return ResponseEntity.ok()
                .headers(headers)
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    @PostMapping("/profiles/import")
    public String importProfilesCsv(
            @AuthenticationPrincipal VpimonUserDetails principal,
            @RequestParam("file") MultipartFile file,
            RedirectAttributes redirectAttributes) {
        if (file == null || file.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Please choose a CSV file to import.");
            return "redirect:/compare";
        }
        try {
            int count = csvService.importUserProfilesCsv(principal.getUserId(), file.getInputStream());
            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Imported " + count + " custom salary " + (count == 1 ? "profile" : "profiles") + ".");
        } catch (SalaryComparisonException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        } catch (IOException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", "Failed to read the uploaded CSV file.");
        }
        return "redirect:/compare";
    }

    private BigDecimal parseLocalizedDecimal(String raw, String labelKey, Locale locale) {
        String label = messageSource.getMessage(labelKey, null, locale);
        return numberParser.parseDecimal(raw, locale, label, SalaryComparisonException::new);
    }

    private String toChartJson(List<YearlyComparisonRow> rows) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < rows.size(); i++) {
            YearlyComparisonRow row = rows.get(i);
            if (i > 0) {
                sb.append(',');
            }
            sb.append("{\"year\":").append(row.year())
                    .append(",\"userNominal\":").append(row.userNominalAnnual().toPlainString())
                    .append(",\"userRequired\":").append(row.userRequiredAnnual().toPlainString())
                    .append(",\"profile\":").append(row.profileAnnual() != null ? row.profileAnnual().toPlainString() : "null")
                    .append(",\"delta\":").append(row.deltaAnnual() != null ? row.deltaAnnual().toPlainString() : "null")
                    .append(",\"deltaPct\":").append(row.deltaPct() != null ? row.deltaPct().toPlainString() : "null")
                    .append(",\"milestone\":").append(row.userMilestone())
                    .append('}');
        }
        sb.append(']');
        return sb.toString();
    }

    private TariffCatalogDto.TableOption resolveSelectedTable(
            List<TariffCatalogDto.TableOption> catalog, UUID tableId) {
        if (catalog.isEmpty()) {
            return null;
        }
        if (tableId != null) {
            for (TariffCatalogDto.TableOption t : catalog) {
                if (t.id().equals(tableId)) {
                    return t;
                }
            }
        }
        return catalog.getFirst();
    }

    private TariffCatalogDto.EntryOption resolveSelectedEntry(
            TariffCatalogDto.TableOption table, UUID entryId) {
        if (table == null || table.entries().isEmpty()) {
            return null;
        }
        if (entryId != null) {
            for (TariffCatalogDto.EntryOption e : table.entries()) {
                if (e.id().equals(entryId)) {
                    return e;
                }
            }
        }
        return table.entries().getFirst();
    }

    private TariffCatalogDto.StepOption resolveSelectedStep(
            TariffCatalogDto.EntryOption entry, String step) {
        if (entry == null || entry.steps().isEmpty()) {
            return null;
        }
        if (step != null && !step.isBlank()) {
            for (TariffCatalogDto.StepOption s : entry.steps()) {
                if (s.step().equals(step.trim())) {
                    return s;
                }
            }
        }
        return entry.steps().getFirst();
    }

    private String toTariffCatalogJson(List<TariffCatalogDto.TableOption> catalog) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < catalog.size(); i++) {
            TariffCatalogDto.TableOption t = catalog.get(i);
            if (i > 0) {
                sb.append(',');
            }
            sb.append("{\"id\":\"").append(t.id()).append('"')
                    .append(",\"name\":\"").append(escapeJson(t.name())).append('"')
                    .append(",\"profile\":\"").append(escapeJson(t.profile())).append('"')
                    .append(",\"entries\":[");
            for (int j = 0; j < t.entries().size(); j++) {
                TariffCatalogDto.EntryOption e = t.entries().get(j);
                if (j > 0) {
                    sb.append(',');
                }
                sb.append("{\"id\":\"").append(e.id()).append('"')
                        .append(",\"payGroup\":\"").append(escapeJson(e.payGroup())).append('"')
                        .append(",\"steps\":[");
                for (int k = 0; k < e.steps().size(); k++) {
                    TariffCatalogDto.StepOption s = e.steps().get(k);
                    if (k > 0) {
                        sb.append(',');
                    }
                    sb.append("{\"step\":\"").append(escapeJson(s.step())).append('"')
                            .append(",\"amount\":").append(s.latestAmount().toPlainString())
                            .append('}');
                }
                sb.append("]}");
            }
            sb.append("]}");
        }
        sb.append(']');
        return sb.toString();
    }

    private String escapeJson(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\").replace("\"", "\\\"").replace("<", "\\u003c");
    }
}
