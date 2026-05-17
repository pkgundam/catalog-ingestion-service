package com.aisre.catalog.common.catalog;

import com.aisre.catalog.common.logging.LogFields;
import com.aisre.catalog.common.logging.StructuredLogger;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

/**
 * In-memory cache of the PRD-12 service catalog. Loads {@code service-catalog.yaml} from the
 * classpath (bundled from repo-root {@code config/} by the Gradle resources source set) at startup,
 * validates every required field, and exposes {@link #lookup(String)} for downstream callers
 * (Logger / Planner agents in the AI-SRE flow).
 *
 * <p>Validation is intentionally manual rather than annotation-driven: when a field is missing we
 * want the failure message to name the exact path (e.g., {@code
 * catalog-ingestion-service.azure.resourceGroup}) so an operator can edit the YAML and restart
 * without spelunking through the schema definition.
 */
@Component
public class ServiceCatalog {

  private static final ObjectMapper YAML_MAPPER =
      new ObjectMapper(new YAMLFactory())
          .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

  private static final StructuredLogger LOG = StructuredLogger.forClass(ServiceCatalog.class);

  private final ResourceLoader resourceLoader;
  private final String catalogLocation;
  private Map<String, CatalogEntry> entries = Map.of();

  public ServiceCatalog(
      ResourceLoader resourceLoader,
      @Value("${catalog.service-catalog.location:classpath:service-catalog.yaml}")
          String catalogLocation) {
    this.resourceLoader = resourceLoader;
    this.catalogLocation = catalogLocation;
  }

  @PostConstruct
  void loadAndValidate() {
    Resource resource = resourceLoader.getResource(catalogLocation);
    if (!resource.exists()) {
      throw new IllegalStateException(
          "Service catalog not found at " + catalogLocation + " (PRD-12)");
    }
    Root root;
    try (InputStream in = resource.getInputStream()) {
      root = YAML_MAPPER.readValue(in, new TypeReference<Root>() {});
    } catch (IOException ex) {
      throw new IllegalStateException(
          "Service catalog at " + catalogLocation + " could not be parsed as YAML", ex);
    }
    if (root == null || root.services() == null || root.services().isEmpty()) {
      throw new IllegalStateException(
          "Service catalog at " + catalogLocation + " has no `services` entries (PRD-12)");
    }
    root.services().forEach(ServiceCatalog::validateEntry);
    this.entries = Map.copyOf(root.services());
    LOG.info(
        "service-catalog.loaded",
        Map.of(
            LogFields.OPERATION,
            "service-catalog",
            "catalogLocation",
            catalogLocation,
            "entryCount",
            String.valueOf(entries.size())));
  }

  /** Returns the catalog entry for {@code serviceId}, or empty if no such entry exists. */
  public Optional<CatalogEntry> lookup(String serviceId) {
    return Optional.ofNullable(entries.get(serviceId));
  }

  private static void validateEntry(String serviceId, CatalogEntry entry) {
    requireField(serviceId, "displayName", entry.displayName());
    requireField(serviceId, "domain", entry.domain());
    requireField(serviceId, "environment", entry.environment());
    requireField(serviceId, "repo", entry.repo());
    requireField(serviceId, "defaultBranch", entry.defaultBranch());
    requireField(serviceId, "team", entry.team());
    requireField(serviceId, "slackChannel", entry.slackChannel());
    requireField(serviceId, "jiraProject", entry.jiraProject());
    requireNonEmpty(serviceId, "owners", entry.owners());
    requireObject(serviceId, "azure", entry.azure());
    requireField(serviceId, "azure.resourceGroup", entry.azure().resourceGroup());
    requireField(serviceId, "azure.aksCluster", entry.azure().aksCluster());
    requireField(serviceId, "azure.namespace", entry.azure().namespace());
    requireField(serviceId, "azure.appInsightsName", entry.azure().appInsightsName());
    requireField(serviceId, "azure.logAnalyticsWorkspace", entry.azure().logAnalyticsWorkspace());
    requireObject(serviceId, "runtime", entry.runtime());
    requireField(serviceId, "runtime.language", entry.runtime().language());
    requireField(serviceId, "runtime.framework", entry.runtime().framework());
    requireField(
        serviceId, "runtime.containerImage or runtime.deploymentName", anyOf(entry.runtime()));
    requireObject(serviceId, "allowedActions", entry.allowedActions());
    requireObject(serviceId, "allowedActions.aiSre", entry.allowedActions().aiSre());
  }

  private static String anyOf(CatalogEntry.Runtime runtime) {
    if (runtime.containerImage() != null && !runtime.containerImage().isBlank()) {
      return runtime.containerImage();
    }
    return runtime.deploymentName();
  }

  private static void requireField(String serviceId, String path, String value) {
    if (value == null || value.isBlank()) {
      throw new IllegalStateException(
          "Service catalog entry `" + serviceId + "` is missing required field `" + path + "`");
    }
  }

  private static void requireNonEmpty(String serviceId, String path, List<?> value) {
    if (value == null || value.isEmpty()) {
      throw new IllegalStateException(
          "Service catalog entry `" + serviceId + "` is missing required field `" + path + "`");
    }
  }

  private static void requireObject(String serviceId, String path, Object value) {
    if (value == null) {
      throw new IllegalStateException(
          "Service catalog entry `" + serviceId + "` is missing required field `" + path + "`");
    }
  }

  record Root(Map<String, CatalogEntry> services) {}
}
