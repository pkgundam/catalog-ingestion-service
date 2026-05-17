package com.aisre.catalog.common.catalog;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

/**
 * One service entry from {@code config/service-catalog.yaml}, matching the PRD-12 schema. The
 * loader fails application startup if any required field is missing — null values here are not a
 * valid runtime state; the entries are validated once at boot.
 *
 * <p>Unknown YAML keys are ignored so the catalog schema can grow (e.g., add Backstage-only fields)
 * without breaking older runtimes.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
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

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Azure(
      String resourceGroup,
      String aksCluster,
      String namespace,
      String appInsightsName,
      String logAnalyticsWorkspace) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record Runtime(
      String language, String framework, String containerImage, String deploymentName) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record AllowedActions(AiSre aiSre) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  public record AiSre(
      boolean diagnose, boolean createPullRequest, boolean autoMerge, boolean deploy) {}
}
