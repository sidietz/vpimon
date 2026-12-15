package de.oberamsystems.vpimon.web;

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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.oberamsystems.vpimon.AbstractIntegrationTest;
import de.oberamsystems.vpimon.security.VpimonUserDetails;
import de.oberamsystems.vpimon.user.AppUser;
import de.oberamsystems.vpimon.user.AppUserRepository;
import de.oberamsystems.vpimon.user.UserRole;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

class SalaryHistoryWebIT extends AbstractIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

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
    void d3WebJarIsServedPublicly() throws Exception {
        mockMvc.perform(get("/webjars/d3/dist/d3.min.js"))
                .andExpect(status().isOk());
    }

    @Test
    void historyPageRequiresAuthenticationAndSupportsCrudExportImportWithD3() throws Exception {
        mockMvc.perform(get("/history"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        AppUser member = upsertVerifiedUser("web-history@example.com");
        VpimonUserDetails principal = new VpimonUserDetails(member);

        // Create entry via POST
        mockMvc.perform(post("/history")
                        .with(csrf())
                        .with(user(principal))
                        .param("effectiveDate", "2020-01-01")
                        .param("amount", "50000")
                        .param("salaryPeriod", "ANNUAL")
                        .param("label", "Initial Role"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/history"));

        // History page renders D3 chart script, JSON payload, Bootstrap v6 Menus & Dialogs, zero <select>
        mockMvc.perform(get("/history").with(user(principal)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/webjars/d3/dist/d3.min.js")))
                .andExpect(content().string(containsString("vpimon-history-chart-data")))
                .andExpect(content().string(containsString("Initial Role")))
                .andExpect(content().string(containsString("data-bs-toggle=\"menu\"")))
                .andExpect(content().string(containsString("data-bs-toggle=\"dialog\"")))
                .andExpect(content().string(not(containsString("<select"))));

        // Export CSV
        mockMvc.perform(get("/history/export").with(user(principal)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("salary-history.csv")))
                .andExpect(content().string(containsString("2020-01-01,50000.00,ANNUAL,Initial Role")));

        // Import CSV
        String csvContent = "effective_date,amount,salary_period,label\n2023-01-01,62000.00,ANNUAL,Imported Raise\n";
        MockMultipartFile file = new MockMultipartFile(
                "file", "import.csv", "text/csv", csvContent.getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/history/import")
                        .file(file)
                        .with(csrf())
                        .with(user(principal)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/history"));

        mockMvc.perform(get("/history").with(user(principal)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Imported Raise")));
    }

    private AppUser upsertVerifiedUser(String email) {
        return userRepository.findByEmailIgnoreCase(email).orElseGet(() -> {
            OffsetDateTime now = OffsetDateTime.now(getAppZoneId());
            AppUser u = new AppUser();
            u.setEmail(email);
            u.setPasswordHash(passwordEncoder.encode("WebHistoryPass12!"));
            u.setRole(UserRole.USER);
            u.setEmailVerified(true);
            u.setEnabled(true);
            u.setCreatedAt(now);
            u.setUpdatedAt(now);
            return userRepository.save(u);
        });
    }
}
