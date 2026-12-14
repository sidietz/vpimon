package de.oberamsystems.vpimon;

import org.springframework.boot.SpringApplication;

public class TestVpimonApplication {

	public static void main(String[] args) {
		SpringApplication.from(VpimonApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
