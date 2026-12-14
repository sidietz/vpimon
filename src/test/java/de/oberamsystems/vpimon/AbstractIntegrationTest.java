package de.oberamsystems.vpimon;

import de.oberamsystems.vpimon.config.TimeZoneConfig;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
public abstract class AbstractIntegrationTest {

    @ServiceConnection
    protected static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer("postgres:18-alpine")
                    .withDatabaseName("vpimon_test")
                    .withUsername("vpimon")
                    .withPassword("vpimon_test_secret")
                    .withInitScript("db/schema-init.sql");

    static {
        POSTGRES.start();
    }

    @Autowired
    protected TimeZoneConfig timeZoneConfig;

    protected ZoneId getAppZoneId() {
        return timeZoneConfig.getZoneId();
    }
}
