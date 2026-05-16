package com.aisre.catalog;

import org.springframework.boot.SpringApplication;

public class TestCatalogIngestionApplication {

	public static void main(String[] args) {
		SpringApplication.from(CatalogIngestionApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
