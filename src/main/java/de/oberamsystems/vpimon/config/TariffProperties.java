package de.oberamsystems.vpimon.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;

@Getter
@Setter
@ConfigurationProperties(prefix = "vpimon.tariffs")
public class TariffProperties {

    private Resource tablesResource = new ClassPathResource("data/tariff-tables.csv");

    private Resource stepsResource = new ClassPathResource("data/tariff-steps.csv");

    private boolean seedOnStartup = true;
}
