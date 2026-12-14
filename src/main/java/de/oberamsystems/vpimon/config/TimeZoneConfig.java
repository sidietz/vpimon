package de.oberamsystems.vpimon.config;

import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TimeZoneConfig {

    private final ZoneId zoneId;

    public TimeZoneConfig(
            @Value("${spring.jpa.properties.hibernate.jdbc.time_zone}") String timeZone) {
        this.zoneId = ZoneId.of(timeZone);
    }

    public ZoneId getZoneId() {
        return zoneId;
    }
}
