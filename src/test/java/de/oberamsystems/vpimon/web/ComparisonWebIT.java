package de.oberamsystems.vpimon.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.oberamsystems.vpimon.AbstractIntegrationTest;
import de.oberamsystems.vpimon.calculator.SalaryPeriod;
import de.oberamsystems.vpimon.comparison.SalaryProfileCsvService;
import de.oberamsystems.vpimon.history.SalaryHistoryService;
import de.oberamsystems.vpimon.security.VpimonUserDetails;
import de.oberamsystems.vpimon.user.AppUser;
import de.oberamsystems.vpimon.user.AppUserRepository;
import de.oberamsystems.vpimon.user.UserRole;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

class ComparisonWebIT extends AbstractIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private SalaryHistoryService historyService;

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
    void comparePageRequiresAuthPlacesNavbarBetweenHistoryAndAccountAndSupportsCustomProfilesAndCsv() throws Exception {
        mockMvc.perform(get("/compare"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        AppUser member = upsertVerifiedUser("web-compare@example.com");
        VpimonUserDetails principal = new VpimonUserDetails(member);
        historyService.createEntry(
                member.getId(), LocalDate.of(2020, 1, 1), new BigDecimal("52000"), SalaryPeriod.ANNUAL, "Baseline");

        MvcResult result = mockMvc.perform(get("/compare").with(user(principal)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("German A10")))
                .andExpect(content().string(containsString("TVöD E12")))
                .andExpect(content().string(containsString("IG Metall EG8")))
                .andExpect(content().string(containsString("/webjars/d3/dist/d3.min.js")))
                .andExpect(content().string(containsString("vpimon-compare-chart-data")))
                .andExpect(content().string(containsString("data-bs-toggle=\"menu\"")))
                .andExpect(content().string(containsString("data-bs-toggle=\"dialog\"")))
                .andExpect(content().string(not(containsString("<select"))))
                .andReturn();

        // Verify navbar ordering: History -> Compare -> Account
        String html = result.getResponse().getContentAsString();
        int historyIdx = html.indexOf("href=\"/history\"");
        int compareIdx = html.indexOf("href=\"/compare\"");
        int accountIdx = html.indexOf("href=\"/account\"");
        assertThat(historyIdx).isPositive();
        assertThat(compareIdx).isGreaterThan(historyIdx);
        assertThat(accountIdx).isGreaterThan(compareIdx);

        // Create a USER_DEFINED profile with fractional 2,5% yearly increase (default DE locale)
        mockMvc.perform(post("/compare/profiles")
                        .with(csrf())
                        .with(user(principal))
                        .param("name", "My +2.5% Target")
                        .param("startYear", "2020")
                        .param("startingAmount", "50000")
                        .param("salaryPeriod", "ANNUAL")
                        .param("annualIncreasePct", "2,5")
                        .param("additionalCompensationType", "EXTRA_MONTHS")
                        .param("additionalCompensationValue", "1,00")
                        .param("additionalCompensationLabel", "13th month salary"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/compare?profileId=*"));

        // Export user profiles CSV
        mockMvc.perform(get("/compare/profiles/export").with(user(principal)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("salary-profiles.csv")))
                .andExpect(content().string(containsString("My +2.5% Target")))
                .andExpect(content().string(containsString("2.50")));

        // Import user profile CSV
        String csvContent = SalaryProfileCsvService.HEADER + "\n"
                + ",FORMULA,Imported +3.25%,Custom import,,DE,EXTRA_MONTHS,1.00,13th month salary,,,ANNUAL,,2021,54000.00,3.25\n";
        MockMultipartFile file = new MockMultipartFile(
                "file", "profiles.csv", "text/csv", csvContent.getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/compare/profiles/import")
                        .file(file)
                        .with(csrf())
                        .with(user(principal)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/compare"));

        mockMvc.perform(get("/compare").with(user(principal)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Imported +3.25%")));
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
