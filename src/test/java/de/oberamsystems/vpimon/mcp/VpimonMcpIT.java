package de.oberamsystems.vpimon.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.oberamsystems.vpimon.AbstractIntegrationTest;
import de.oberamsystems.vpimon.api.SalaryCalculationApiResponse;
import de.oberamsystems.vpimon.api.VpiApiResponse;
import de.oberamsystems.vpimon.calculator.SalaryPeriod;
import java.math.BigDecimal;
import java.util.Arrays;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@TestPropertySource(properties = "vpimon.mcp.bearer-token=test-mcp-secret-token-2026")
class VpimonMcpIT extends AbstractIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private VpimonMcpTools mcpTools;

    @Autowired
    private ToolCallbackProvider toolCallbackProvider;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
    }

    @Test
    void registersAndExecutesMcpTools() {
        ToolCallback[] callbacks = toolCallbackProvider.getToolCallbacks();
        assertThat(Arrays.stream(callbacks).map(c -> c.getToolDefinition().name()))
                .contains("calculate_inflation_adjusted_salary", "get_vpi_summary");

        VpiApiResponse summary = mcpTools.getVpiSummary(2024, "DE");
        assertThat(summary.countryCode()).isEqualTo("DE");
        assertThat(summary.monthlyEntries()).hasSize(12);

        SalaryCalculationApiResponse calc = mcpTools.calculateInflationAdjustedSalary(
                new BigDecimal("50000"), 2020, null, 2024, null, SalaryPeriod.ANNUAL, "DE");
        assertThat(calc.adjustedSalary()).isGreaterThan(new BigDecimal("50000"));
        assertThat(calc.baseVpi().year()).isEqualTo(2020);
        assertThat(calc.targetVpi().year()).isEqualTo(2024);
    }

    @Test
    void enforcesBearerTokenAuthOnMcpEndpoint() throws Exception {
        String initPayload = """
                {
                  "jsonrpc": "2.0",
                  "id": 1,
                  "method": "initialize",
                  "params": {
                    "protocolVersion": "2025-03-26",
                    "capabilities": {},
                    "clientInfo": { "name": "vpimon-it", "version": "1.0.0" }
                  }
                }
                """;

        // Missing Authorization header -> 401
        mockMvc.perform(post("/mcp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                        .content(initPayload))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer realm=\"vpimon-mcp\""));

        // Invalid Bearer token -> 401
        mockMvc.perform(post("/mcp")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer wrong-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                        .content(initPayload))
                .andExpect(status().isUnauthorized());

        // Valid Bearer token -> passes security filter (not 401/403)
        MvcResult authorizedResult = mockMvc.perform(post("/mcp")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer test-mcp-secret-token-2026")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                        .content(initPayload))
                .andReturn();
        assertThat(authorizedResult.getResponse().getStatus()).isNotIn(401, 403);
    }
}
