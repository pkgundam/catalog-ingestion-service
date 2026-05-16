plugins {
	java
	jacoco
	id("org.springframework.boot") version "3.5.14"
	id("io.spring.dependency-management") version "1.1.7"
	id("com.diffplug.spotless") version "6.25.0"
	id("net.ltgt.errorprone") version "4.0.1"
	id("org.owasp.dependencycheck") version "10.0.4"
}

group = "com.aisre"
version = "0.0.1-SNAPSHOT"
description = "Catalog ingestion service - Spring Boot 3 / Java 21 backend (POC)"

java {
	toolchain {
		languageVersion = JavaLanguageVersion.of(21)
	}
}

repositories {
	mavenCentral()
}

dependencies {
	implementation("org.springframework.boot:spring-boot-starter-actuator")
	implementation("org.springframework.boot:spring-boot-starter-data-jpa")
	implementation("org.springframework.boot:spring-boot-starter-validation")
	implementation("org.springframework.boot:spring-boot-starter-web")

	implementation("org.flywaydb:flyway-core")
	implementation("org.flywaydb:flyway-database-postgresql")
	runtimeOnly("org.postgresql:postgresql")

	implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:2.6.0")
	implementation("net.logstash.logback:logstash-logback-encoder:7.4")
	implementation("org.apache.commons:commons-csv:1.11.0")
	implementation("io.micrometer:micrometer-registry-prometheus")

	errorprone("com.google.errorprone:error_prone_core:2.31.0")

	testImplementation("org.springframework.boot:spring-boot-starter-test")
	testImplementation("org.springframework.boot:spring-boot-testcontainers")
	testImplementation("org.testcontainers:junit-jupiter")
	testImplementation("org.testcontainers:postgresql")
	testImplementation("io.rest-assured:rest-assured:5.5.0")
	testImplementation("org.assertj:assertj-core")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<Test> {
	useJUnitPlatform()
	finalizedBy(tasks.jacocoTestReport)
}

tasks.jacocoTestReport {
	dependsOn(tasks.test)
	reports {
		xml.required.set(true)
		html.required.set(true)
	}
}

spotless {
	java {
		googleJavaFormat("1.22.0")
		target("src/**/*.java")
		removeUnusedImports()
		trimTrailingWhitespace()
		endWithNewline()
	}
	kotlinGradle {
		target("**/*.gradle.kts")
	}
}

tasks.named("check") {
	dependsOn("spotlessCheck")
}

tasks.withType<JavaCompile>().configureEach {
	options.errorprone {
		disableWarningsInGeneratedCode.set(true)
		excludedPaths.set(".*/build/generated/.*")
	}
}

dependencyCheck {
	failBuildOnCVSS = 7.0f
	suppressionFile = "config/owasp-suppressions.xml"
	formats = listOf("HTML", "JSON")
	nvd.apiKey = System.getenv("NVD_API_KEY") ?: ""
}
