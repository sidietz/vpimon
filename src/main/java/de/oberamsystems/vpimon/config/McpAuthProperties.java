package de.oberamsystems.vpimon.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "vpimon.mcp")
public class McpAuthProperties {

    /**
     * Static Bearer token protecting Spring AI MCP endpoints (/mcp, /mcp/**, /sse).
     * Intentionally empty by default (fail-closed until configured via VPIMON_MCP_BEARER_TOKEN).
     */
    private String bearerToken = "";

    public boolean isTokenConfigured() {
        return bearerToken != null && !bearerToken.isBlank();
    }
}
