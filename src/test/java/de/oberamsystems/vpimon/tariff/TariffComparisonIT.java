package de.oberamsystems.vpimon.tariff;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.oberamsystems.vpimon.AbstractIntegrationTest;
import de.oberamsystems.vpimon.calculator.SalaryPeriod;
import de.oberamsystems.vpimon.comparison.SalaryComparisonReport;
import de.oberamsystems.vpimon.comparison.SalaryComparisonService;
import de.oberamsystems.vpimon.history.SalaryHistoryService;
import de.oberamsystems.vpimon.security.VpimonUserDetails;
import de.oberamsystems.vpimon.user.AppUser;
import de.oberamsystems.vpimon.user.AppUserRepository;
import de.oberamsystems.vpimon.user.UserRole;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

class TariffComparisonIT extends AbstractIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private TariffService tariffService;

    @Autowired
    private SalaryComparisonService comparisonService;

    @Autowired
    private SalaryHistoryService historyService;

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
    }

    @Test
    void seedsNormalizedTariffTablesAndComparesCascadingSelectionInServiceAndUi() throws Exception {
        List<TariffCatalogDto.TableOption> catalog = tariffService.loadCatalog();
        assertThat(catalog)
                .extracting(TariffCatalogDto.TableOption::tableCode)
                .containsExactlyInAnyOrder("DE_TVOED_BUND", "DE_IGM_BAYERN", "DE_A_BAYERN");

        TariffCatalogDto.TableOption igm = catalog.stream()
                .filter(t -> "DE_IGM_BAYERN".equals(t.tableCode()))
                .findFirst()
                .orElseThrow();
        assertThat(igm.entries()).hasSize(12);

        TariffCatalogDto.EntryOption eg1 = igm.entries().stream()
                .filter(e -> "EG 1".equals(e.payGroup()))
                .findFirst()
                .orElseThrow();
        assertThat(eg1.steps()).extracting(TariffCatalogDto.StepOption::step).containsExactly("A");

        TariffCatalogDto.EntryOption eg4 = igm.entries().stream()
                .filter(e -> "EG 4".equals(e.payGroup()))
                .findFirst()
                .orElseThrow();
        assertThat(eg4.steps()).extracting(TariffCatalogDto.StepOption::step).containsExactly("A", "B", "C");

        TariffCatalogDto.EntryOption eg8 = igm.entries().stream()
                .filter(e -> "EG 8".equals(e.payGroup()))
                .findFirst()
                .orElseThrow();

        // Compare multi-year user history (2020..2026) against IG Metall Bayern EG 8 / Stufe B (2026: 4525.00/mo * 13 = 58825.00/yr)
        AppUser member = upsertVerifiedUser("tariff-compare@example.com");
        historyService.createEntry(
                member.getId(), LocalDate.of(2020, 1, 1), new BigDecimal("55000"), SalaryPeriod.ANNUAL, "2020 Role");
        historyService.createEntry(
                member.getId(), LocalDate.of(2026, 1, 1), new BigDecimal("60000"), SalaryPeriod.ANNUAL, "2026 Role");

        SalaryComparisonReport report = comparisonService.buildTariffComparisonReport(
                member.getId(), igm.id(), eg8.id(), "B");
        assertThat(report.hasComparisonData()).isTrue();
        assertThat(report.comparedYearCount()).isEqualTo(7); // 2020..2026 all compared via VPI back-projection
        assertThat(report.yearlyRows()).hasSize(7);
        assertThat(report.yearlyRows()).allSatisfy(row -> assertThat(row.hasProfileData()).isTrue());
        assertThat(report.latestProfileAnnual()).isEqualByComparingTo("58825.00");
        assertThat(report.latestDeltaAnnual()).isEqualByComparingTo("1175.00");
        // 2020 VPI-back-projected tariff is lower than 2026 nominal 58825.00, so cumulative delta spans all 7 years
        assertThat(report.yearlyRows().getFirst().profileAnnual()).isLessThan(new BigDecimal("50000.00"));
        assertThat(report.cumulativeDeltaAnnual()).isGreaterThan(new BigDecimal("10000.00"));

        // Verify cascading Bootstrap v6 Menus and tariff query params on GET /compare
        VpimonUserDetails principal = new VpimonUserDetails(member);
        mockMvc.perform(get("/compare")
                        .with(user(principal))
                        .param("tariffTableId", igm.id().toString())
                        .param("tariffEntryId", eg8.id().toString())
                        .param("tariffStep", "B"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("vpimon-tariff-catalog")))
                .andExpect(content().string(containsString("IG Metall ERA Bayern — EG 8 / Stufe B")))
                .andExpect(content().string(containsString("58.825,00 €")))
                .andExpect(content().string(not(containsString("<select"))));
    }

    private AppUser upsertVerifiedUser(String email) {
        return userRepository.findByEmailIgnoreCase(email).orElseGet(() -> {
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
        });
    }
}
