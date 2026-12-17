package de.oberamsystems.vpimon.api;

import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.oberamsystems.vpimon.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

class VpiRestControllerIT extends AbstractIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
    }

    @Test
    void returnsPublicVpiSummaryAndMonthlyBreakdown() throws Exception {
        mockMvc.perform(get("/api/v1/vpi"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.countryCode", is("DE")))
                .andExpect(jsonPath("$.indexBase", is("2020=100")))
                .andExpect(jsonPath("$.earliestYear", is(1991)))
                .andExpect(jsonPath("$.latestYear", is(2026)))
                .andExpect(jsonPath("$.annualSummaries", hasSize(greaterThan(30))))
                .andExpect(jsonPath("$.monthlyEntries", hasSize(0)));

        mockMvc.perform(get("/api/v1/vpi").param("year", "2024"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.annualSummaries", hasSize(1)))
                .andExpect(jsonPath("$.annualSummaries[0].year", is(2024)))
                .andExpect(jsonPath("$.monthlyEntries", hasSize(12)));
    }

    @Test
    void calculatesInflationAdjustedSalaryAndReturnsPre2002DmEquivalent() throws Exception {
        mockMvc.perform(get("/api/v1/calculate")
                        .param("salary", "50000")
                        .param("baseYear", "2020")
                        .param("targetYear", "2024")
                        .param("period", "ANNUAL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.countryCode", is("DE")))
                .andExpect(jsonPath("$.indexBase", is("2020=100")))
                .andExpect(jsonPath("$.salaryPeriod", is("ANNUAL")))
                .andExpect(jsonPath("$.originalSalary", is(50000.00)))
                .andExpect(jsonPath("$.adjustedSalary", is(notNullValue())))
                .andExpect(jsonPath("$.cumulativeInflationPct", is(notNullValue())))
                .andExpect(jsonPath("$.baseVpi.year", is(2020)))
                .andExpect(jsonPath("$.targetVpi.year", is(2024)));

        mockMvc.perform(get("/api/v1/calculate")
                        .param("salary", "3000")
                        .param("baseYear", "1995")
                        .param("targetYear", "2026")
                        .param("period", "MONTHLY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.originalSalaryDm", is(notNullValue())))
                .andExpect(jsonPath("$.targetVpi.partialYear", is(true)));
    }

    @Test
    void returnsRfc9457ProblemDetailForInvalidInputAndUnavailableData() throws Exception {
        mockMvc.perform(get("/api/v1/calculate")
                        .param("salary", "-100")
                        .param("baseYear", "2020"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status", is(400)))
                .andExpect(jsonPath("$.title", is("Invalid Request")))
                .andExpect(jsonPath("$.detail", is(notNullValue())));

        mockMvc.perform(get("/api/v1/vpi").param("year", "1950"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status", is(404)))
                .andExpect(jsonPath("$.title", is("VPI Data Unavailable")));
    }

    @Test
    void rejectsMutatingMethodsOnReadOnlyApi() throws Exception {
        mockMvc.perform(post("/api/v1/vpi"))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/vpi"))
                .andExpect(status().isForbidden());
    }
}
