package de.oberamsystems.vpimon.config;

import java.nio.file.Path;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;

@Getter
@Setter
@ConfigurationProperties(prefix = "vpimon.profiles")
public class SalaryProfileProperties {

    private Resource seedResource = new ClassPathResource("data/salary-profiles.csv");

    private Path overrideFile;

    private boolean seedOnStartup = true;
}
