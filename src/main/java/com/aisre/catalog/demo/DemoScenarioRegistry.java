package com.aisre.catalog.demo;

import java.util.List;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Catalogue of AI-SRE training scenarios the demo controller exposes. Hard-coded rather than YAML
 * because the set of scenarios is tightly coupled to specific code paths (planted bugs, simulate
 * flags, seed CSVs) — drift here would break the AI-SRE demo narrative. Future scenarios (N+1
 * query, conn-pool leak, timezone bug, retry storm, bad DB config — discussed for T-021+) get a new
 * row in {@link #SCENARIOS} when each plant lands.
 *
 * <p>Bean is only loaded when {@code app.poc-mode=true}; production deployments never wire this in.
 */
@Component
@ConditionalOnProperty(name = "app.poc-mode", havingValue = "true")
public class DemoScenarioRegistry {

  private static final List<DemoScenario> SCENARIOS =
      List.of(
          new DemoScenario(
              "missing-required-field",
              "Missing required field",
              "Upload seed_missing_required_field.csv. Worker emits one validation.failed ERROR per"
                  + " row with errorCode=MISSING_REQUIRED_FIELD.",
              List.of("validation.failed"),
              "code_change_required",
              false,
              3),
          new DemoScenario(
              "null-image",
              "Null primary image",
              "Upload seed_null_image.csv against a mapping that includes an image rule. Worker"
                  + " emits validation.failed with errorCode=NULL_IMAGE.",
              List.of("validation.failed"),
              "code_change_required",
              false,
              3),
          new DemoScenario(
              "price-parse-failed",
              "Price parse error",
              "Upload seed_bad_price.csv. MappingEngine.parsePrice throws on malformed currency;"
                  + " emits validation.failed with errorCode=PRICE_PARSE_FAILED.",
              List.of("validation.failed"),
              "code_change_required",
              false,
              3),
          new DemoScenario(
              "unknown-category",
              "Unknown category",
              "Upload seed_unknown_category.csv. lookupCategory rejects category not in"
                  + " allowedCategories; emits validation.failed with errorCode=UNKNOWN_CATEGORY.",
              List.of("validation.failed"),
              "code_change_required",
              false,
              3),
          new DemoScenario(
              "duplicate-sku",
              "Duplicate SKU within file",
              "Upload seed_duplicate_sku.csv. Worker detects intra-file duplicates and emits"
                  + " validation.failed with errorCode=DUPLICATE_SKU.",
              List.of("validation.failed"),
              "code_change_required",
              false,
              3),
          new DemoScenario(
              "bogus-mapping-version",
              "Bogus mapping version (simulate flag)",
              "Upload happy CSV with simulate=bogusMappingVersion. Worker fails the whole job and"
                  + " emits ingestion.failed with errorCode=BAD_MAPPING_VERSION.",
              List.of("ingestion.failed"),
              "human_input_required",
              false,
              3),
          new DemoScenario(
              "unsupported-format",
              "Unsupported file format (simulate flag)",
              "Upload happy CSV with simulate=unsupportedFormat. Worker fails the job with"
                  + " errorCode=UNSUPPORTED_FORMAT.",
              List.of("ingestion.failed"),
              "human_input_required",
              false,
              3),
          new DemoScenario(
              "publish-timeout",
              "Publish timeout (simulate flag)",
              "POST /catalog/publish?simulate=timeout. PublishWorker waits then emits"
                  + " publish.timeout ERROR with errorCode=PUBLISH_TIMEOUT.",
              List.of("publish.timeout"),
              "transient",
              false,
              5),
          new DemoScenario(
              "plant-bug-npe",
              "NullPointerException in MappingEngine (planted code-fixable bug)",
              "Upload seed_npe_missing_column.csv against a mapping that has a non-required"
                  + " brand->trim rule. MappingEngine.apply falls through to applyTransform(\"trim\","
                  + " null), JVM throws NullPointerException. Worker catches it and emits"
                  + " ingestion.row.exception with full stack trace. Fix: move the `continue;`"
                  + " outside the `if (rule.required())` block in MappingEngine.apply.",
              List.of("ingestion.row.exception"),
              "code_change_required",
              false,
              4),
          new DemoScenario(
              "plant-bug-category-drop",
              "Silent wrong-data: ProductRepository.search drops categoryId filter",
              "POST /products/search with categoryId=APPAREL. The buggy JPQL query omits the"
                  + " categoryId clause and returns products from every category. No error logs"
                  + " emitted; the bug is visible only by comparing the input filter against the"
                  + " returned data. inlineEvidence in the response includes both. Fix: add the"
                  + " missing AND clause in ProductRepository.search.",
              List.of(),
              "human_input_required",
              true,
              1));

  public List<DemoScenario> all() {
    return SCENARIOS;
  }

  public Optional<DemoScenario> findById(String id) {
    return SCENARIOS.stream().filter(s -> s.id().equals(id)).findFirst();
  }
}
