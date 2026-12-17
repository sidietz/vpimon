package de.oberamsystems.vpimon.mcp;

import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class McpToolsConfig {

    @Bean
    ToolCallbackProvider vpimonToolCallbackProvider(VpimonMcpTools vpimonMcpTools) {
        return MethodToolCallbackProvider.builder()
                .toolObjects(vpimonMcpTools)
                .build();
    }
}
