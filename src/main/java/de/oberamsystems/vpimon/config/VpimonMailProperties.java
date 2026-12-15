package de.oberamsystems.vpimon.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "vpimon.mail")
public class VpimonMailProperties {

    private String from = "noreply@vpimon.local";

    private String baseUrl = "http://localhost:8080";
}
