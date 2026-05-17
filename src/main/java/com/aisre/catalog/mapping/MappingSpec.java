package com.aisre.catalog.mapping;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * Typed representation of the mapping spec stored in {@code mapping_version.spec} (jsonb). Deep
 * validation of rule semantics is deferred to T-008b; this record only guarantees the JSON is
 * well-formed and structurally parseable.
 */
public record MappingSpec(List<MappingRule> rules, List<String> allowedCategories) {

  public record MappingRule(
      String source,
      String target,
      boolean required,
      String transform,
      @JsonProperty("default") String defaultValue) {}
}
