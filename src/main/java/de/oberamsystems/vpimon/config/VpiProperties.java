package de.oberamsystems.vpimon.config;

import java.nio.file.Path;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;

@Getter
@Setter
@ConfigurationProperties(prefix = "vpimon.vpi")
public class VpiProperties {

    private Resource seedResource = new ClassPathResource("data/vpi.csv");

    private Path overrideFile;

    private String defaultCountryCode = "DE";

    private boolean seedOnStartup = true;
}
