package de.oberamsystems.vpimon.comparison;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.oberamsystems.vpimon.AbstractIntegrationTest;
import de.oberamsystems.vpimon.calculator.SalaryPeriod;
import de.oberamsystems.vpimon.history.SalaryHistoryService;
import de.oberamsystems.vpimon.user.AppUser;
import de.oberamsystems.vpimon.user.AppUserRepository;
import de.oberamsystems.vpimon.user.UserRole;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.password.PasswordEncoder;

class SalaryComparisonServiceIT extends AbstractIntegrationTest {

    @Autowired
    private SalaryComparisonService comparisonService;

    @Autowired
    private SalaryProfileService profileService;

    @Autowired
    private SalaryProfileCsvService csvService;

    @Autowired
    private SalaryProfileRepository profileRepository;

    @Autowired
    private SalaryHistoryService historyService;

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void seedsSystemWideProfilesIdempotentlyWithThirteenthMonthDefault() throws Exception {
        List<SalaryProfile> seeded = profileService.listSystemProfiles();
        assertThat(seeded)
                .extracting(SalaryProfile::getCode)
                .contains("DE_A10", "DE_TVOED_E12", "DE_IGM_EG8");

        SalaryProfile a10 = profileRepository.findByCode("DE_A10").orElseThrow();
        assertThat(a10.getScope()).isEqualTo(ProfileScope.SYSTEM_WIDE);
        assertThat(a10.getUser()).isNull();
        assertThat(a10.getAdditionalCompensationType()).isEqualTo(AdditionalCompensationType.EXTRA_MONTHS);
        assertThat(a10.getAdditionalCompensationValue()).isEqualByComparingTo("1.00");
        assertThat(a10.getAdditionalCompensationLabel()).isEqualTo("13th month salary");

        // Re-importing the bundled CSV is idempotent (no duplicate profiles)
        int countBefore = profileService.listSystemProfiles().size();
        try (var in = new ClassPathResource("data/salary-profiles.csv").getInputStream()) {
            int upserted = csvService.importSystemWideCsv(in);
            assertThat(upserted).isEqualTo(3);
        }
        assertThat(profileService.listSystemProfiles()).hasSize(countBefore);
    }

    @Test
    void comparesUserHistoryAgainstScheduleAndFractionalFormulaWithAdditionalCompensation() {
        AppUser alice = createUser("alice-compare@example.com");
        AppUser bob = createUser("bob-compare@example.com");

        historyService.createEntry(
                alice.getId(), LocalDate.of(2020, 1, 1), new BigDecimal("52000"), SalaryPeriod.ANNUAL, "Base 2020");
        historyService.createEntry(
                alice.getId(), LocalDate.of(2024, 1, 1), new BigDecimal("60000"), SalaryPeriod.ANNUAL, "Raise 2024");

        // Compare against seeded SYSTEM_WIDE German A10
        SalaryProfile a10 = profileRepository.findByCode("DE_A10").orElseThrow();
        SalaryComparisonReport a10Report = comparisonService.buildComparisonReport(alice.getId(), a10.getId());
        assertThat(a10Report.hasComparisonData()).isTrue();
        assertThat(a10Report.selectedProfile().id()).isEqualTo(a10.getId());
        assertThat(a10Report.yearlyRows()).hasSize(7); // 2020..2026
        // 2020 A10 monthly = 3545.00 -> annual base = 42540.00 -> +1 extra month (3545.00) = 46085.00
        assertThat(a10Report.yearlyRows().getFirst().profileAnnual()).isEqualByComparingTo("46085.00");
        assertThat(a10Report.yearlyRows().getFirst().deltaAnnual()).isEqualByComparingTo("5915.00");
        assertThat(a10Report.cumulativeDeltaAnnual()).isNotNull();

        // Create USER_DEFINED formula profile with fractional 2.5% yearly increase and 13th month salary
        FormulaSalaryProfile custom = profileService.createUserFormulaProfile(
                alice.getId(),
                "Target +2.5%",
                "Custom fractional benchmark",
                2020,
                new BigDecimal("48000"),
                SalaryPeriod.ANNUAL,
                new BigDecimal("2.5"),
                AdditionalCompensationType.EXTRA_MONTHS,
                new BigDecimal("1.00"),
                "13th month salary");

        // Bob cannot view, compare, update, or delete Alice's USER_DEFINED profile
        assertThatThrownBy(() -> comparisonService.buildComparisonReport(bob.getId(), custom.getId()))
                .isInstanceOf(SalaryComparisonException.class);
        assertThatThrownBy(() -> profileService.deleteUserProfile(bob.getId(), custom.getId()))
                .isInstanceOf(SalaryComparisonException.class);
        // Neither Alice nor Bob can delete a SYSTEM_WIDE profile
        assertThatThrownBy(() -> profileService.deleteUserProfile(alice.getId(), a10.getId()))
                .isInstanceOf(SalaryComparisonException.class);

        SalaryComparisonReport customReport = comparisonService.buildComparisonReport(alice.getId(), custom.getId());
        // 2020: base 48000 + 1 extra month (4000) = 52000.00 -> delta = 0.00
        assertThat(customReport.yearlyRows().get(0).profileAnnual()).isEqualByComparingTo("52000.00");
        assertThat(customReport.yearlyRows().get(0).deltaAnnual()).isEqualByComparingTo("0.00");
        // 2021: base 48000 * 1.025 = 49200; + 49200/12 (4100) = 53300.00
        assertThat(customReport.yearlyRows().get(1).profileAnnual()).isEqualByComparingTo("53300.00");
        assertThat(customReport.yearlyRows().get(1).deltaAnnual()).isEqualByComparingTo("-1300.00");
    }

    @Test
    void exportsAndImportsProfilesCsvAtomicallyWithOwnershipAndFormulaNeutralization() {
        AppUser source = createUser("csv-prof-src@example.com");
        AppUser target = createUser("csv-prof-dst@example.com");

        profileService.createUserFormulaProfile(
                source.getId(),
                "=SUM(A1:A2)",
                "Formula test, Berlin",
                2021,
                new BigDecimal("50000"),
                SalaryPeriod.ANNUAL,
                new BigDecimal("2.75"),
                AdditionalCompensationType.FIXED_ANNUAL_EUR,
                new BigDecimal("3000"),
                "Jahressonderzahlung");

        // Export source's USER_DEFINED profile
        String userCsv = csvService.exportProfilesCsv(source.getId(), null);
        assertThat(userCsv).contains(SalaryProfileCsvService.HEADER);
        assertThat(userCsv).contains("'=SUM(A1:A2)");
        assertThat(userCsv).contains("\"Formula test, Berlin\"");
        assertThat(userCsv).contains("2.75");

        // Also export a SYSTEM_WIDE profile as template and import it into target as USER_DEFINED
        SalaryProfile tvoed = profileRepository.findByCode("DE_TVOED_E12").orElseThrow();
        String systemCsv = csvService.exportProfilesCsv(target.getId(), tvoed.getId());
        assertThat(systemCsv).contains("DE_TVOED_E12,SCHEDULE");

        int importedFormula = csvService.importUserProfilesCsv(
                target.getId(), new ByteArrayInputStream(userCsv.getBytes(StandardCharsets.UTF_8)));
        int importedSchedule = csvService.importUserProfilesCsv(
                target.getId(), new ByteArrayInputStream(systemCsv.getBytes(StandardCharsets.UTF_8)));
        assertThat(importedFormula).isEqualTo(1);
        assertThat(importedSchedule).isEqualTo(1);

        List<SalaryProfile> targetProfiles = profileService.listUserProfiles(target.getId());
        assertThat(targetProfiles).hasSize(2);
        assertThat(targetProfiles).allSatisfy(p -> {
            assertThat(p.getScope()).isEqualTo(ProfileScope.USER_DEFINED);
            assertThat(p.getCode()).isNull();
        });

        // Malformed CSV rolls back entire transaction
        String badCsv = SalaryProfileCsvService.HEADER + "\n"
                + ",FORMULA,Valid Profile,,,DE,NONE,0.00,,,,ANNUAL,,2020,50000.00,2.50\n"
                + ",FORMULA,Bad Profile,,,DE,NONE,0.00,,,,ANNUAL,,2020,-100.00,2.50\n";
        assertThatThrownBy(() -> csvService.importUserProfilesCsv(
                target.getId(), new ByteArrayInputStream(badCsv.getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(SalaryComparisonException.class);
        assertThat(profileService.listUserProfiles(target.getId())).hasSize(2);
    }

    @Test
    void deletesUserDefinedProfilesWhenUserIsDeleted() {
        AppUser ephemeral = createUser("ephemeral-compare@example.com");
        profileService.createUserFormulaProfile(
                ephemeral.getId(),
                "Temp Profile",
                null,
                2022,
                new BigDecimal("45000"),
                SalaryPeriod.ANNUAL,
                new BigDecimal("3.00"),
                AdditionalCompensationType.PERCENT_OF_BASE,
                new BigDecimal("8.33"),
                "Bonus");
        assertThat(profileService.listUserProfiles(ephemeral.getId())).hasSize(1);

        userRepository.delete(ephemeral);
        userRepository.flush();

        assertThat(profileService.listUserProfiles(ephemeral.getId())).isEmpty();
    }

    private AppUser createUser(String email) {
        OffsetDateTime now = OffsetDateTime.now(getAppZoneId());
        AppUser user = new AppUser();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode("StrongPassphrase!2026"));
        user.setRole(UserRole.USER);
        user.setEmailVerified(true);
        user.setEnabled(true);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        return userRepository.save(user);
    }
}
