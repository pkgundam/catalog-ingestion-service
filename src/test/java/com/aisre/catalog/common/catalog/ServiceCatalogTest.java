package com.aisre.catalog.common.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.DefaultResourceLoader;

class ServiceCatalogTest {

  @Test
  void loadsValidCatalogFromClasspathAndExposesLookup() {
    ServiceCatalog catalog =
        new ServiceCatalog(new DefaultResourceLoader(), "classpath:service-catalog.yaml");
    catalog.loadAndValidate();

    assertThat(catalog.lookup("catalog-ingestion-service"))
        .hasValueSatisfying(
            entry -> {
              assertThat(entry.displayName()).isEqualTo("Retail Product Catalog Ingestion Service");
              assertThat(entry.domain()).isEqualTo("merchandising");
              assertThat(entry.environment()).isEqualTo("demo");
              assertThat(entry.repo()).contains("catalog-ingestion-service");
              assertThat(entry.team()).isEqualTo("merchandising-platform");
              assertThat(entry.owners()).containsExactly("merch-platform-owner@example.com");
              assertThat(entry.azure().resourceGroup()).isEqualTo("rg-ai-sre-sdlc-demo");
              assertThat(entry.runtime().language()).isEqualTo("java");
              assertThat(entry.allowedActions().aiSre().diagnose()).isTrue();
              assertThat(entry.allowedActions().aiSre().autoMerge()).isFalse();
            });
  }

  @Test
  void lookupReturnsEmptyForUnknownServiceId() {
    ServiceCatalog catalog =
        new ServiceCatalog(new DefaultResourceLoader(), "classpath:service-catalog.yaml");
    catalog.loadAndValidate();

    assertThat(catalog.lookup("not-a-service")).isEmpty();
  }

  @Test
  void missingRequiredFieldFailsStartupWithSpecificFieldPath(@TempDir Path tmp) throws IOException {
    Path yaml = tmp.resolve("bad.yaml");
    Files.writeString(
        yaml,
        """
        services:
          broken-service:
            displayName: "Broken"
            domain: "merchandising"
            environment: "demo"
            repo: "github.com/x/y"
            defaultBranch: "main"
            team: "platform"
            slackChannel: "#x"
            jiraProject: "X"
            owners:
              - "owner@example.com"
            azure:
              resourceGroup: "rg"
              aksCluster: "aks"
              namespace: "ns"
              appInsightsName: "appi"
              # logAnalyticsWorkspace intentionally omitted
            runtime:
              language: "java"
              framework: "spring-boot"
              containerImage: "acr/x"
            allowedActions:
              aiSre:
                diagnose: true
                createPullRequest: false
                autoMerge: false
                deploy: false
        """);

    ServiceCatalog catalog = new ServiceCatalog(new DefaultResourceLoader(), "file:" + yaml);

    assertThatThrownBy(catalog::loadAndValidate)
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("broken-service")
        .hasMessageContaining("azure.logAnalyticsWorkspace");
  }

  @Test
  void missingTopLevelObjectFailsWithIllegalStateException(@TempDir Path tmp) throws IOException {
    Path yaml = tmp.resolve("no-azure.yaml");
    Files.writeString(
        yaml,
        """
        services:
          broken-service:
            displayName: "Broken"
            domain: "merchandising"
            environment: "demo"
            repo: "github.com/x/y"
            defaultBranch: "main"
            team: "platform"
            slackChannel: "#x"
            jiraProject: "X"
            owners:
              - "owner@example.com"
            # azure block omitted entirely
            runtime:
              language: "java"
              framework: "spring-boot"
              containerImage: "acr/x"
            allowedActions:
              aiSre:
                diagnose: true
                createPullRequest: false
                autoMerge: false
                deploy: false
        """);

    ServiceCatalog catalog = new ServiceCatalog(new DefaultResourceLoader(), "file:" + yaml);

    assertThatThrownBy(catalog::loadAndValidate)
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("broken-service")
        .hasMessageContaining("azure");
  }

  @Test
  void missingCatalogFileFailsStartup(@TempDir Path tmp) {
    ServiceCatalog catalog =
        new ServiceCatalog(
            new DefaultResourceLoader(), "file:" + tmp.resolve("does-not-exist.yaml"));

    assertThatThrownBy(catalog::loadAndValidate)
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("Service catalog not found");
  }

  @Test
  void emptyServicesMapFailsStartup(@TempDir Path tmp) throws IOException {
    Path yaml = tmp.resolve("empty.yaml");
    Files.writeString(yaml, "services: {}\n");

    ServiceCatalog catalog = new ServiceCatalog(new DefaultResourceLoader(), "file:" + yaml);

    assertThatThrownBy(catalog::loadAndValidate)
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("no `services` entries");
  }
}
