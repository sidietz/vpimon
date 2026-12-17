package de.oberamsystems.vpimon.tariff;

import de.oberamsystems.vpimon.config.TariffProperties;
import java.io.IOException;
import java.io.InputStream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@Order(25)
@RequiredArgsConstructor
public class TariffDataSeeder implements ApplicationRunner {

    private final TariffProperties properties;
    private final TariffService tariffService;

    @Override
    public void run(ApplicationArguments args) throws IOException {
        if (!properties.isSeedOnStartup()) {
            log.info("Normalized tariff matrix seeding disabled via vpimon.tariffs.seed-on-startup=false");
            return;
        }
        try (InputStream tablesIn = properties.getTablesResource().getInputStream();
             InputStream stepsIn = properties.getStepsResource().getInputStream()) {
            int count = tariffService.importNormalizedCsvs(tablesIn, stepsIn);
            log.info("Normalized tariff matrix seed completed: upserted {} tariff step row(s)", count);
        }
    }
}
