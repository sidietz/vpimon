package de.oberamsystems.vpimon.history;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.oberamsystems.vpimon.AbstractIntegrationTest;
import de.oberamsystems.vpimon.calculator.SalaryPeriod;
import de.oberamsystems.vpimon.user.AppUser;
import de.oberamsystems.vpimon.user.AppUserRepository;
import de.oberamsystems.vpimon.user.UserRole;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

class SalaryHistoryServiceIT extends AbstractIntegrationTest {

    @Autowired
    private SalaryHistoryService historyService;

    @Autowired
    private SalaryHistoryCsvService csvService;

    @Autowired
    private SalaryEntryRepository salaryEntryRepository;

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void buildsMultiYearProgressionAndEnforcesStrictOwnership() {
        AppUser alice = createUser("alice-history@example.com");
        AppUser bob = createUser("bob-history@example.com");

        SalaryEntry first = historyService.createEntry(
                alice.getId(), LocalDate.of(2020, 1, 1), new BigDecimal("50000"), SalaryPeriod.ANNUAL, "Start");
        SalaryEntry second = historyService.createEntry(
                alice.getId(), LocalDate.of(2023, 6, 1), new BigDecimal("5500"), SalaryPeriod.MONTHLY, "Promotion");

        // Bob cannot access, update, or delete Alice's entries
        assertThatThrownBy(() -> historyService.getOwnedEntry(bob.getId(), first.getId()))
                .isInstanceOf(SalaryHistoryException.class);
        assertThatThrownBy(() -> historyService.deleteEntry(bob.getId(), second.getId()))
                .isInstanceOf(SalaryHistoryException.class);
        assertThat(historyService.buildProgressionReport(bob.getId()).isEmpty()).isTrue();

        SalaryProgressionReport report = historyService.buildProgressionReport(alice.getId());
        assertThat(report.isEmpty()).isFalse();
        assertThat(report.entries()).hasSize(2);
        assertThat(report.latestYear()).isEqualTo(2026);
        assertThat(report.latestMonthCount()).isEqualTo(11);
        assertThat(report.latestPartialYear()).isTrue();

        // Yearly rows span 2020..2026 (7 rows)
        assertThat(report.yearlyRows()).hasSize(7);
        assertThat(report.yearlyRows().getFirst().year()).isEqualTo(2020);
        assertThat(report.yearlyRows().getFirst().activeNominalAnnual()).isEqualByComparingTo("50000.00");
        assertThat(report.yearlyRows().getFirst().requiredAnnual()).isEqualByComparingTo("50000.00");

        // 2023 onwards uses 5500 * 12 = 66,000.00 EUR nominal
        assertThat(report.latestNominalAnnual()).isEqualByComparingTo("66000.00");
        assertThat(report.latestRequiredAnnual()).isBetween(new BigDecimal("62000.00"), new BigDecimal("63000.00"));
        assertThat(report.latestRealDifferenceAnnual()).isPositive();
    }

    @Test
    void exportsAndImportsCsvAtomicallyWithFormulaNeutralization() {
        AppUser source = createUser("csv-export@example.com");
        AppUser target = createUser("csv-import@example.com");

        historyService.createEntry(
                source.getId(), LocalDate.of(2019, 3, 1), new BigDecimal("48000"), SalaryPeriod.ANNUAL, "=SUM(A1:A2)");
        historyService.createEntry(
                source.getId(), LocalDate.of(2022, 1, 1), new BigDecimal("4500.50"), SalaryPeriod.MONTHLY, "Raise, Berlin");

        String csv = csvService.exportCsv(source.getId());
        assertThat(csv).contains("effective_date,amount,salary_period,label");
        assertThat(csv).contains("'=SUM(A1:A2)");
        assertThat(csv).contains("\"Raise, Berlin\"");

        int imported = csvService.importCsv(target.getId(), new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)));
        assertThat(imported).isEqualTo(2);
        assertThat(historyService.listEntries(target.getId())).hasSize(2);

        // Malformed row rolls back entire import transaction
        String badCsv = """
                effective_date,amount,salary_period,label
                2021-01-01,52000.00,ANNUAL,Valid row
                2022-01-01,-100.00,ANNUAL,Invalid negative
                """;
        assertThatThrownBy(() -> csvService.importCsv(
                target.getId(), new ByteArrayInputStream(badCsv.getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(SalaryHistoryException.class);
        // Count remains 2 (valid row before failure was rolled back)
        assertThat(historyService.listEntries(target.getId())).hasSize(2);
    }

    @Test
    void deletingUserCascadesSalaryEntries() {
        AppUser user = createUser("cascade-salary@example.com");
        SalaryEntry saved = historyService.createEntry(
                user.getId(), LocalDate.of(2021, 5, 1), new BigDecimal("54000"), SalaryPeriod.ANNUAL, "Temp");
        assertThat(salaryEntryRepository.findById(saved.getId())).isPresent();

        userRepository.delete(user);
        userRepository.flush();

        assertThat(salaryEntryRepository.findById(saved.getId())).isEmpty();
    }

    private AppUser createUser(String email) {
        OffsetDateTime now = OffsetDateTime.now(getAppZoneId());
        AppUser user = new AppUser();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode("StrongHistoryPass1!"));
        user.setRole(UserRole.USER);
        user.setEmailVerified(true);
        user.setEnabled(true);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        return userRepository.save(user);
    }
}
