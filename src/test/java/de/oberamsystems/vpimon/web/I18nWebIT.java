package de.oberamsystems.vpimon.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.oberamsystems.vpimon.AbstractIntegrationTest;
import de.oberamsystems.vpimon.config.WebI18nConfig;
import de.oberamsystems.vpimon.security.VpimonUserDetails;
import de.oberamsystems.vpimon.user.AppUser;
import de.oberamsystems.vpimon.user.AppUserRepository;
import de.oberamsystems.vpimon.user.UserRole;
import jakarta.servlet.http.Cookie;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.Properties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

class I18nWebIT extends AbstractIntegrationTest {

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
    void messageBundlesHaveIdenticalKeys() throws Exception {
        Properties en = new Properties();
        Properties de = new Properties();
        try (var enReader = new InputStreamReader(
                new ClassPathResource("messages.properties").getInputStream(), StandardCharsets.UTF_8);
             var deReader = new InputStreamReader(
                     new ClassPathResource("messages_de.properties").getInputStream(), StandardCharsets.UTF_8)) {
            en.load(enReader);
            de.load(deReader);
        }
        assertThat(de.stringPropertyNames()).containsExactlyInAnyOrderElementsOf(en.stringPropertyNames());
    }

    @Test
    void defaultsToGermanAndPersistsLanguageSwitchInCookie() throws Exception {
        // Default request (no cookie) renders German with German month names and zero <select>
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("lang=\"de\"")))
                .andExpect(content().string(containsString("vpi-monitor.de")))
                .andExpect(content().string(containsString("Inflationsbereinigter Gehaltsrechner")))
                .andExpect(content().string(containsString("Januar")))
                .andExpect(content().string(containsString("März")))
                .andExpect(content().string(not(containsString("<select"))));

        // Switching to English sets VPIMON_LANG=en cookie and renders English
        mockMvc.perform(get("/").param("lang", "en"))
                .andExpect(status().isOk())
                .andExpect(cookie().value(WebI18nConfig.LANG_COOKIE_NAME, "en"))
                .andExpect(content().string(containsString("lang=\"en\"")))
                .andExpect(content().string(containsString("cpi-monitor.org")))
                .andExpect(content().string(containsString("Inflation-Adjusted Salary Calculator")))
                .andExpect(content().string(containsString("January")));

        // Subsequent request carrying VPIMON_LANG=en cookie stays in English without ?lang
        mockMvc.perform(get("/").cookie(new Cookie(WebI18nConfig.LANG_COOKIE_NAME, "en")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("lang=\"en\"")))
                .andExpect(content().string(containsString("cpi-monitor.org")))
                .andExpect(content().string(containsString("Inflation-Adjusted Salary Calculator")));
    }

    @Test
    void enforcesStrictLocaleMatchingDecimalSeparatorsOnCalculatorAndForms() throws Exception {
        // German (default): integer and comma succeed; dot is rejected
        mockMvc.perform(get("/")
                        .param("salary", "50000")
                        .param("baseYear", "2020")
                        .param("targetYear", "2024"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("50.000,00 €")));

        mockMvc.perform(get("/")
                        .param("salary", "4166,67")
                        .param("salaryPeriod", "MONTHLY")
                        .param("baseYear", "2020")
                        .param("targetYear", "2024"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("4.166,67 €")));

        mockMvc.perform(get("/")
                        .param("salary", "4166.67")
                        .param("baseYear", "2020")
                        .param("targetYear", "2024"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Bitte ein Komma als Dezimaltrennzeichen")));

        // English (cookie): integer and dot succeed; comma is rejected
        Cookie enCookie = new Cookie(WebI18nConfig.LANG_COOKIE_NAME, "en");
        mockMvc.perform(get("/")
                        .cookie(enCookie)
                        .param("salary", "4166.67")
                        .param("salaryPeriod", "MONTHLY")
                        .param("baseYear", "2020")
                        .param("targetYear", "2024"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("4,166.67 €")));

        mockMvc.perform(get("/")
                        .cookie(enCookie)
                        .param("salary", "4166,67")
                        .param("baseYear", "2020")
                        .param("targetYear", "2024"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("please use a dot as decimal separator")));

        // Compare custom profile creation with German comma decimal (2,5%) vs rejected dot (2.5%)
        AppUser member = upsertVerifiedUser("i18n-compare@example.com");
        VpimonUserDetails principal = new VpimonUserDetails(member);

        mockMvc.perform(post("/compare/profiles")
                        .with(csrf())
                        .with(user(principal))
                        .param("name", "DE Ziel +2,5%")
                        .param("startYear", "2020")
                        .param("startingAmount", "50000")
                        .param("salaryPeriod", "ANNUAL")
                        .param("annualIncreasePct", "2,5")
                        .param("additionalCompensationType", "EXTRA_MONTHS")
                        .param("additionalCompensationValue", "1,00")
                        .param("additionalCompensationLabel", "13. Monatsgehalt"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("successMessage"));

        mockMvc.perform(post("/compare/profiles")
                        .with(csrf())
                        .with(user(principal))
                        .param("name", "DE Invalid Dot")
                        .param("startYear", "2020")
                        .param("startingAmount", "50000")
                        .param("salaryPeriod", "ANNUAL")
                        .param("annualIncreasePct", "2.5")
                        .param("additionalCompensationType", "NONE"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("errorMessage"));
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
