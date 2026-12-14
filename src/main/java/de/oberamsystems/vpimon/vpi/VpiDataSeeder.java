package de.oberamsystems.vpimon.vpi;

import de.oberamsystems.vpimon.config.VpiProperties;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class VpiDataSeeder implements ApplicationRunner {

    private final VpiProperties properties;
    private final VpiImportService importService;

    @Override
    public void run(ApplicationArguments args) throws IOException {
        if (!properties.isSeedOnStartup()) {
            log.info("VPI startup seeding disabled via vpimon.vpi.seed-on-startup=false");
            return;
        }

        Path overrideFile = properties.getOverrideFile();
        try (InputStream inputStream = openSeedStream(overrideFile)) {
            VpiImportResult result = importService.importCsv(inputStream, properties.getDefaultCountryCode());
            log.info(
                    "VPI startup seed completed for {}: inserted={}, updated={}, unchanged={}, total={}",
                    result.countryCode(),
                    result.inserted(),
                    result.updated(),
                    result.unchanged(),
                    result.totalProcessed());
        }
    }

    private InputStream openSeedStream(Path overrideFile) throws IOException {
        if (overrideFile != null) {
            log.info("Loading VPI seed data from override file: {}", overrideFile);
            return Files.newInputStream(overrideFile);
        }
        log.info("Loading VPI seed data from classpath resource: {}", properties.getSeedResource().getDescription());
        return properties.getSeedResource().getInputStream();
    }
}
