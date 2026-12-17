package de.oberamsystems.vpimon.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.oberamsystems.vpimon.AbstractIntegrationTest;
import de.oberamsystems.vpimon.config.WebI18nConfig;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

class CalculatorControllerIT extends AbstractIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    private MockMvc mockMvc;

    @BeforeEach
    void setUpMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
    }

    @Test
    void calculatorPageLoadsAnonymouslyWithBootstrapV6MenusAndNoSelectElements() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Inflationsbereinigter Gehaltsrechner")))
                .andExpect(content().string(containsString("Weitere Funktionen mit einem Konto freischalten")))
                .andExpect(content().string(containsString("Gehaltsprofil-Vergleich")))
                .andExpect(content().string(containsString("CSV-Import &amp; -Export")))
                .andExpect(content().string(containsString("data-bs-toggle=\"menu\"")))
                .andExpect(content().string(containsString("data-bs-toggle=\"drawer\"")))
                .andExpect(content().string(containsString("class=\"drawer drawer-end\"")))
                .andExpect(content().string(containsString("class=\"drawer-header")))
                .andExpect(content().string(containsString("class=\"drawer-body\"")))
                .andExpect(content().string(containsString("lg:align-items-center")))
                .andExpect(content().string(not(containsString("align-items-lg-center"))))
                .andExpect(content().string(containsString("/webjars/bootstrap/dist/css/bootstrap.min.css")))
                .andExpect(content().string(not(containsString("<select"))))
                .andExpect(content().string(not(containsString("data-bs-toggle=\"dropdown\""))));

        // English locale shows English account features callout
        mockMvc.perform(get("/").cookie(new Cookie(WebI18nConfig.LANG_COOKIE_NAME, "en")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Unlock More Features with an Account")))
                .andExpect(content().string(containsString("Salary Profile Comparison")));

        // Authenticated users do not see the anonymous account callout
        mockMvc.perform(get("/").with(user("member@example.com").roles("USER")))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("accountCtaHeading"))));
    }

    @Test
    void bootstrapV6WebJarCssIsServed() throws Exception {
        mockMvc.perform(get("/webjars/bootstrap/dist/css/bootstrap.min.css"))
                .andExpect(status().isOk());
    }

    @Test
    void calculatesAnnualSalaryWith2026PartialYearNotice() throws Exception {
        mockMvc.perform(get("/")
                        .param("salary", "50000")
                        .param("salaryPeriod", "ANNUAL")
                        .param("baseYear", "2020")
                        .param("targetYear", "2026"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("50.000,00")))
                .andExpect(content().string(containsString("Teiljahresdurchschnitt")))
                .andExpect(content().string(containsString("11")))
                .andExpect(content().string(containsString("Basis-VPI (2020)")));
    }

    @Test
    void calculatesMonthlyPre2002SalaryAndDisplaysDmEquivalent() throws Exception {
        mockMvc.perform(get("/")
                        .param("salary", "3000")
                        .param("salaryPeriod", "MONTHLY")
                        .param("baseYear", "1995")
                        .param("baseMonth", "1")
                        .param("targetYear", "2026")
                        .param("targetMonth", "11"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("3.000,00")))
                .andExpect(content().string(containsString("5.365,06")))
                .andExpect(content().string(containsString("DM-Äquivalent (vor 2002)")))
                .andExpect(content().string(containsString("5.867,49")));
    }

    @Test
    void rendersInlineValidationErrorsAndPreservesUserInput() throws Exception {
        mockMvc.perform(get("/")
                        .param("salary", "-100")
                        .param("baseYear", "2020")
                        .param("targetYear", "2026"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("alert theme-danger")))
                .andExpect(content().string(containsString("greater than zero")))
                .andExpect(content().string(containsString("value=\"-100\"")));

        mockMvc.perform(get("/")
                        .param("salary", "50000")
                        .param("baseYear", "2020")
                        .param("targetYear", "2026")
                        .param("targetMonth", "12"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("alert theme-danger")))
                .andExpect(content().string(containsString("2026-12")));
    }
}
