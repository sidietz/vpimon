package de.oberamsystems.vpimon.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.oberamsystems.vpimon.AbstractIntegrationTest;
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
                .andExpect(content().string(containsString("German VPI Salary Inflation Calculator")))
                .andExpect(content().string(containsString("data-bs-toggle=\"menu\"")))
                .andExpect(content().string(containsString("data-bs-toggle=\"drawer\"")))
                .andExpect(content().string(containsString("/webjars/bootstrap/dist/css/bootstrap.min.css")))
                .andExpect(content().string(not(containsString("<select"))))
                .andExpect(content().string(not(containsString("data-bs-toggle=\"dropdown\""))));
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
                .andExpect(content().string(containsString("50,000.00")))
                .andExpect(content().string(containsString("11")))
                .andExpect(content().string(containsString("of 12 published months")))
                .andExpect(content().string(containsString("VPI Index Used (2020 = 100)")));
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
                .andExpect(content().string(containsString("3,000.00")))
                .andExpect(content().string(containsString("5,365.06")))
                .andExpect(content().string(containsString("Pre-2002 DM:")))
                .andExpect(content().string(containsString("5,867.49")));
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
