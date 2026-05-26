package com.aisre.catalog.common.errors;

import static org.assertj.core.api.Assertions.assertThat;

import com.aisre.catalog.mapping.MappingEngine;
import com.aisre.catalog.mapping.MappingResult;
import com.aisre.catalog.mapping.MappingSpec;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ErrorCodeTest {

  @Test
  void missingRequiredFieldSkipsTransformsAndOutput() {
    MappingSpec spec =
        new MappingSpec(List.of(new MappingSpec.MappingRule("sku", "sku", true, null, null)), null);

    MappingResult result = new MappingEngine().apply(spec, Map.of("name", "Sample"));

    assertThat(result.product()).doesNotContainKey("sku");
    assertThat(result.errors()).hasSize(1);
    MappingResult.MappingError error = result.errors().get(0);
    assertThat(error.errorCode()).isEqualTo("MISSING_REQUIRED_FIELD");
    assertThat(error.toString()).contains("sku");
  }
}
