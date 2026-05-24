package com.aisre.catalog.common.errors;

import static org.assertj.core.api.Assertions.assertThat;

import com.aisre.catalog.mapping.MappingEngine;
import com.aisre.catalog.mapping.MappingResult;
import com.aisre.catalog.mapping.MappingSpec;
import com.aisre.catalog.mapping.MappingSpec.MappingRule;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ErrorCodeTest {

  @Test
  void missingRequiredFieldSkipsTransformAndOutput() {
    MappingEngine engine = new MappingEngine();
    MappingSpec spec =
        new MappingSpec(List.of(new MappingRule("sku", "sku", false, "trim", null)), List.of());
    Map<String, String> row = Map.of();

    MappingResult result = engine.apply(spec, row);

    assertThat(result.product()).isEmpty();
    assertThat(result.errors()).isEmpty();
  }
}
