package com.aisre.catalog.common.catalog;

import java.util.List;

/**
 * One service entry from {@code config/service-catalog.yaml}, matching the PRD-12 schema. The
 * loader fails application startup if any required field is missing — null values here are not a
 * valid runtime state; the entries are validated once at boot.
 *
 * <p>The shared {@code YAML_MAPPER} in {@link ServiceCatalog} is configured to ignore unknown
 * properties so the catalog schema can grow (e.g., add Backstage-only fields) without breaking
 * older runtimes; per-record {@code @JsonIgnoreProperties} annotations are intentionally omitted to
 * keep the policy centralised.
 */
public record CatalogEntry(
    String displayName,
    String domain,
    String environment,
    String repo,
    String defaultBranch,
    String team,
    String slackChannel,
    String jiraProject,
    List<String> owners,
    Azure azure,
    Runtime runtime,
    AllowedActions allowedActions) {

  public record Azure(
      String resourceGroup,
      String aksCluster,
      String namespace,
      String appInsightsName,
      String logAnalyticsWorkspace) {}

  public record Runtime(
      String language, String framework, String containerImage, String deploymentName) {}

  public record AllowedActions(AiSre aiSre) {}

  public record AiSre(
      boolean diagnose, boolean createPullRequest, boolean autoMerge, boolean deploy) {}
}
