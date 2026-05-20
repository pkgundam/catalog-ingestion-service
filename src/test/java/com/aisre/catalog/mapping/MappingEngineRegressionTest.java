package com.aisre.catalog.mapping;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MappingEngineRegressionTest {

  private final MappingEngine engine = new MappingEngine();

  @Test
  void apply_optionalMissingValue_withTrimTransform_doesNotErrorAndDoesNotWriteTarget() {
    MappingSpec spec =
        new MappingSpec(
            List.of(
                new MappingSpec.MappingRule("vendor.optional", "optional", false, "trim", null)),
            null);

    MappingResult result = engine.apply(spec, Map.of());

    assertThat(result.errors()).isEmpty();
    assertThat(result.product()).doesNotContainKey("optional");
  }
}
