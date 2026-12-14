package de.oberamsystems.vpimon;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class VpimonApplication {

	public static void main(String[] args) {
		SpringApplication.run(VpimonApplication.class, args);
	}

}
