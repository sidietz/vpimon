package de.oberamsystems.vpimon.comparison;

import de.oberamsystems.vpimon.config.SalaryProfileProperties;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@Order(20)
@RequiredArgsConstructor
public class SalaryProfileSeeder implements ApplicationRunner {

    private final SalaryProfileProperties properties;
    private final SalaryProfileCsvService csvService;

    @Override
    public void run(ApplicationArguments args) throws IOException {
        if (!properties.isSeedOnStartup()) {
            log.info("System-wide salary profile seeding disabled via vpimon.profiles.seed-on-startup=false");
            return;
        }

        Path overrideFile = properties.getOverrideFile();
        try (InputStream inputStream = openSeedStream(overrideFile)) {
            int count = csvService.importSystemWideCsv(inputStream);
            log.info("System-wide salary profile seed completed: upserted {} profile(s)", count);
        }
    }

    private InputStream openSeedStream(Path overrideFile) throws IOException {
        if (overrideFile != null) {
            log.info("Loading system-wide salary profiles from override file: {}", overrideFile);
            return Files.newInputStream(overrideFile);
        }
        log.info(
                "Loading system-wide salary profiles from classpath resource: {}",
                properties.getSeedResource().getDescription());
        return properties.getSeedResource().getInputStream();
    }
}
