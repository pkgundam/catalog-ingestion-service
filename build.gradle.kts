import net.ltgt.gradle.errorprone.errorprone

plugins {
	java
	jacoco
	id("org.springframework.boot") version "3.5.14"
	id("io.spring.dependency-management") version "1.1.7"
	id("com.diffplug.spotless") version "6.25.0"
	id("net.ltgt.errorprone") version "4.0.1"
	// OWASP dependency-check disabled until an NVD_API_KEY is provisioned.
	// First-run NVD download without a key is 15-30+ minutes (CI timed out;
	// local took 30+ min). Re-enable in T-016 once the secret is added to
	// GitHub Actions and a local NVD_API_KEY is set up.
	// id("org.owasp.dependencycheck") version "10.0.4"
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

	implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:2.8.13")
	implementation("net.logstash.logback:logstash-logback-encoder:7.4")
	implementation("org.apache.commons:commons-csv:1.11.0")
	implementation("io.micrometer:micrometer-registry-prometheus")
	implementation("com.fasterxml.jackson.dataformat:jackson-dataformat-yaml")

	errorprone("com.google.errorprone:error_prone_core:2.31.0")

	testImplementation("org.springframework.boot:spring-boot-starter-test")
	testImplementation("org.springframework.boot:spring-boot-testcontainers")
	testImplementation("org.testcontainers:junit-jupiter")
	testImplementation("org.testcontainers:postgresql")
	testImplementation("io.rest-assured:rest-assured:5.5.0")
	testImplementation("org.assertj:assertj-core")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// Generate build-info.properties so Spring Boot exposes a BuildProperties bean
// (used by Actuator /info and by OpenApiConfig for title/version/description).
springBoot {
	buildInfo {
		properties {
			additional.set(mapOf("description" to (project.description ?: "")))
		}
	}
}

// Substitute @project.version@ in application*.yml so logback-spring.xml's
// info.app.version springProperty resolves to the real build version instead
// of silently falling back to its default.
tasks.processResources {
	filesMatching(listOf("application.yml", "application-*.yml")) {
		filter<org.apache.tools.ant.filters.ReplaceTokens>(
			"tokens" to mapOf("project.version" to project.version.toString())
		)
	}
	// PRD-12 service catalog lives at repo-root `config/service-catalog.yaml`
	// (per AGENTS.md "single source of truth"). Bundle it onto the classpath at
	// the jar root so ServiceCatalog can load `classpath:service-catalog.yaml`
	// without a duplicate copy under src/main/resources.
	from("$rootDir/config") {
		include("service-catalog.yaml")
	}
	// T-020: bundle the demo seed CSVs on the classpath under demo-samples/ so
	// DemoScenarioExecutor can drive ingestion scenarios without depending on
	// the repo-root `config/` directory being mounted into the container.
	// Source of truth stays at config/samples/ for the shell trigger script.
	from("$rootDir/config/samples") {
		include("*.csv")
		into("demo-samples")
	}
}

tasks.withType<Test> {
	useJUnitPlatform {
		if (project.hasProperty("skipIntegration")) {
			excludeTags("integration")
		}
	}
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

// OWASP dependency-check configuration — re-enable along with the plugin above
// in T-016 once an NVD_API_KEY is provisioned.
//
// dependencyCheck {
// 	// failBuildOnCVSS = 7.0f  // enable in T-016
// 	suppressionFile = "config/owasp-suppressions.xml"
// 	formats = listOf("HTML", "JUNIT")
// 	outputDirectory = layout.buildDirectory.dir("reports/dependency-check").get().asFile.absolutePath
// 	nvd.apiKey = System.getenv("NVD_API_KEY") ?: ""
// 	// Sonatype OSS Index requires credentials we don't have at POC scale.
// 	// Disable it so NVD-driven analysis runs cleanly.
// 	analyzers.ossIndex.enabled = false
// }
