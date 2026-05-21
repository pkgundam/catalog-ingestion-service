package com.aisre.catalog.demo;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DemoScenarioRegistryTest {

  private final DemoScenarioRegistry registry = new DemoScenarioRegistry();

  @Test
  void all_returnsAllTenScenarios() {
    assertThat(registry.all()).hasSize(10);
    assertThat(registry.all())
        .extracting(DemoScenario::id)
        .containsExactly(
            "missing-required-field",
            "null-image",
            "price-parse-failed",
            "unknown-category",
            "duplicate-sku",
            "bogus-mapping-version",
            "unsupported-format",
            "publish-timeout",
            "plant-bug-npe",
            "plant-bug-category-drop");
  }

  @Test
  void findById_knownScenario_returnsIt() {
    assertThat(registry.findById("plant-bug-npe"))
        .isPresent()
        .get()
        .satisfies(
            s -> {
              assertThat(s.expectedClassification()).isEqualTo("code_change_required");
              assertThat(s.expectedLogEvents()).containsExactly("ingestion.row.exception");
              assertThat(s.silentBug()).isFalse();
            });
  }

  @Test
  void findById_unknownScenario_isEmpty() {
    assertThat(registry.findById("does-not-exist")).isEmpty();
  }

  @Test
  void plantBugCategoryDrop_isMarkedSilent() {
    DemoScenario s = registry.findById("plant-bug-category-drop").orElseThrow();
    assertThat(s.silentBug()).isTrue();
    assertThat(s.expectedLogEvents()).isEmpty();
  }
}
