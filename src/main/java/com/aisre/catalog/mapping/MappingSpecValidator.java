package com.aisre.catalog.mapping;

import com.aisre.catalog.common.errors.FieldError;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Validates the semantic rules of a {@link MappingSpec} before it is persisted. Called on both POST
 * (create) and PUT (add version) paths. Returns a list of field-level errors; callers throw {@link
 * InvalidMappingSpecException} when the list is non-empty.
 */
@Component
public class MappingSpecValidator {

  private static final Set<String> VALID_TRANSFORMS =
      Set.of("parsePrice", "lookupCategory", "trim", "lowercase");

  /**
   * Validates the spec and returns all violations found. Returns an empty list when the spec is
   * valid.
   */
  public List<FieldError> validate(MappingSpec spec) {
    List<FieldError> errors = new ArrayList<>();

    if (spec == null || spec.rules() == null) {
      return errors;
    }

    Set<String> seenTargets = new HashSet<>();
    boolean lookupCategoryUsed = false;

    for (int i = 0; i < spec.rules().size(); i++) {
      MappingSpec.MappingRule rule = spec.rules().get(i);

      // Rule 1: unknown transform value
      if (rule.transform() != null && !VALID_TRANSFORMS.contains(rule.transform())) {
        errors.add(
            new FieldError(
                "spec.rules[" + i + "].transform", "Unknown transform '" + rule.transform() + "'"));
      }

      // Rule 2: duplicate target paths
      if (rule.target() != null) {
        if (!seenTargets.add(rule.target())) {
          errors.add(
              new FieldError(
                  "spec.rules[" + i + "].target", "Duplicate target path '" + rule.target() + "'"));
        }
      }

      // Rule 3: default provided without required=false
      if (rule.defaultValue() != null && rule.required()) {
        errors.add(
            new FieldError(
                "spec.rules[" + i + "].default", "default is only allowed when required is false"));
      }

      if ("lookupCategory".equals(rule.transform())) {
        lookupCategoryUsed = true;
      }
    }

    // Rule 4: allowedCategories must be non-empty when lookupCategory is referenced
    if (lookupCategoryUsed
        && (spec.allowedCategories() == null || spec.allowedCategories().isEmpty())) {
      errors.add(
          new FieldError(
              "spec.allowedCategories",
              "allowedCategories must be non-empty when lookupCategory transform is used"));
    }

    return errors;
  }
}
