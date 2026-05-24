package com.aisre.catalog.mapping;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Pure mapping engine: applies a {@link MappingSpec} to a source row, returning a result. */
@Component
public class MappingEngine {

  static final String MISSING_REQUIRED_FIELD = "MISSING_REQUIRED_FIELD";
  static final String PRICE_PARSE_FAILED = "PRICE_PARSE_FAILED";
  static final String UNKNOWN_CATEGORY = "UNKNOWN_CATEGORY";

  public MappingResult apply(MappingSpec spec, Map<String, String> row) {
    List<MappingResult.MappingError> errors = new ArrayList<>();
    Map<String, Object> product = new LinkedHashMap<>();

    for (MappingSpec.MappingRule rule : spec.rules()) {
      String raw = row.get(rule.source());
      String value = (raw == null || raw.isBlank()) ? rule.defaultValue() : raw;

      if (value == null || value.isBlank()) {
        if (rule.required()) {
          errors.add(
              new MappingResult.MappingError(
                  MISSING_REQUIRED_FIELD,
                  rule.target(),
                  "Required field '" + rule.source() + "' is missing or blank"));
          continue;
        }
      }

      if (rule.transform() != null) {
        try {
          value = applyTransform(rule.transform(), value, spec);
        } catch (TransformException e) {
          errors.add(new MappingResult.MappingError(e.errorCode, rule.target(), e.getMessage()));
          continue;
        }
      }

      setNested(product, rule.target(), value);
    }

    return new MappingResult(product, errors);
  }

  private String applyTransform(String name, String value, MappingSpec spec) {
    return switch (name) {
      case "trim" -> value.trim();
      case "lowercase" -> value.toLowerCase(Locale.ROOT);
      case "parsePrice" -> parsePrice(value);
      case "lookupCategory" -> lookupCategory(value, spec.allowedCategories());
      default -> value;
    };
  }

  private static String parsePrice(String value) {
    try {
      new BigDecimal(value.trim());
      return value.trim();
    } catch (NumberFormatException e) {
      throw new TransformException(PRICE_PARSE_FAILED, "Cannot parse price: '" + value + "'");
    }
  }

  private static String lookupCategory(String value, List<String> allowedCategories) {
    if (value == null || value.isBlank()) {
      throw new TransformException(
          UNKNOWN_CATEGORY, "Category '" + value + "' is not in the allowed list");
    }
    if (allowedCategories == null || allowedCategories.isEmpty()) {
      throw new TransformException(
          UNKNOWN_CATEGORY, "Category '" + value + "' is not in the allowed list");
    }
    String upper = value.trim().toUpperCase(Locale.ROOT);
    boolean allowed =
        allowedCategories.stream()
            .filter(category -> category != null && !category.isBlank())
            .map(category -> category.trim().toUpperCase(Locale.ROOT))
            .anyMatch(upper::equals);
    if (!allowed) {
      throw new TransformException(
          UNKNOWN_CATEGORY, "Category '" + value + "' is not in the allowed list");
    }
    return upper;
  }

  @SuppressWarnings("unchecked")
  private static void setNested(Map<String, Object> map, String path, String value) {
    String[] parts = path.split("\\.", 2);
    if (parts.length == 1) {
      map.put(path, value);
    } else {
      Map<String, Object> nested =
          (Map<String, Object>) map.computeIfAbsent(parts[0], k -> new LinkedHashMap<>());
      setNested(nested, parts[1], value);
    }
  }

  private static class TransformException extends RuntimeException {
    final String errorCode;

    TransformException(String errorCode, String message) {
      super(message);
      this.errorCode = errorCode;
    }
  }
}
