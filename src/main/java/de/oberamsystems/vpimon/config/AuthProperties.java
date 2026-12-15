package de.oberamsystems.vpimon.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "vpimon.auth")
public class AuthProperties {

    private String adminEmail;

    private String adminPassword;

    private boolean registrationEnabled = true;

    private long verificationTokenHours = 24;

    private long passwordResetTokenMinutes = 30;

    private int minPasswordLength = 12;
}
