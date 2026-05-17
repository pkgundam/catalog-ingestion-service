package com.aisre.catalog.mapping;

import java.util.List;
import java.util.Map;

/** Result of applying a {@link MappingSpec} to a single source row via {@link MappingEngine}. */
public record MappingResult(Map<String, Object> product, List<MappingError> errors) {

  public record MappingError(String errorCode, String fieldPath, String message) {}
}
