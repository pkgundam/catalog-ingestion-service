package com.aisre.catalog.mapping;

import static org.assertj.core.api.Assertions.assertThat;

import com.aisre.catalog.common.errors.FieldError;
import java.util.List;
import org.junit.jupiter.api.Test;

class MappingSpecValidatorTest {

  private final MappingSpecValidator validator = new MappingSpecValidator();

  @Test
  void validSpec_noErrors() {
    MappingSpec spec =
        new MappingSpec(
            List.of(
                new MappingSpec.MappingRule("vendor.sku", "productId", true, null, null),
                new MappingSpec.MappingRule("vendor.cost", "price", true, "parsePrice", null),
                new MappingSpec.MappingRule(
                    "vendor.cat", "categoryId", true, "lookupCategory", null)),
            List.of("APPAREL", "ELECTRONICS"));

    assertThat(validator.validate(spec)).isEmpty();
  }

  @Test
  void unknownTransform_returnsError() {
    MappingSpec spec =
        new MappingSpec(
            List.of(new MappingSpec.MappingRule("src", "tgt", true, "badTransform", null)), null);

    List<FieldError> errors = validator.validate(spec);

    assertThat(errors).hasSize(1);
    assertThat(errors.get(0).field()).isEqualTo("spec.rules[0].transform");
    assertThat(errors.get(0).message()).contains("badTransform");
  }

  @Test
  void duplicateTargetPaths_returnsError() {
    MappingSpec spec =
        new MappingSpec(
            List.of(
                new MappingSpec.MappingRule("src1", "productId", true, null, null),
                new MappingSpec.MappingRule("src2", "productId", false, null, null)),
            null);

    List<FieldError> errors = validator.validate(spec);

    assertThat(errors).hasSize(1);
    assertThat(errors.get(0).field()).isEqualTo("spec.rules[1].target");
    assertThat(errors.get(0).message()).contains("productId");
  }

  @Test
  void defaultProvidedWithRequiredTrue_returnsError() {
    MappingSpec spec =
        new MappingSpec(
            List.of(new MappingSpec.MappingRule("src", "currency", true, null, "USD")), null);

    List<FieldError> errors = validator.validate(spec);

    assertThat(errors).hasSize(1);
    assertThat(errors.get(0).field()).isEqualTo("spec.rules[0].default");
  }

  @Test
  void defaultProvidedWithRequiredFalse_isValid() {
    MappingSpec spec =
        new MappingSpec(
            List.of(new MappingSpec.MappingRule("src", "currency", false, null, "USD")), null);

    assertThat(validator.validate(spec)).isEmpty();
  }

  @Test
  void lookupCategoryWithoutAllowedCategories_returnsError() {
    MappingSpec spec =
        new MappingSpec(
            List.of(new MappingSpec.MappingRule("src", "categoryId", true, "lookupCategory", null)),
            null);

    List<FieldError> errors = validator.validate(spec);

    assertThat(errors).hasSize(1);
    assertThat(errors.get(0).field()).isEqualTo("spec.allowedCategories");
  }

  @Test
  void lookupCategoryWithEmptyAllowedCategories_returnsError() {
    MappingSpec spec =
        new MappingSpec(
            List.of(new MappingSpec.MappingRule("src", "categoryId", true, "lookupCategory", null)),
            List.of());

    List<FieldError> errors = validator.validate(spec);

    assertThat(errors).hasSize(1);
    assertThat(errors.get(0).field()).isEqualTo("spec.allowedCategories");
  }

  @Test
  void multipleViolations_allReturned() {
    MappingSpec spec =
        new MappingSpec(
            List.of(
                new MappingSpec.MappingRule("src1", "productId", true, "bogus", null),
                new MappingSpec.MappingRule("src2", "productId", false, null, null)),
            null);

    List<FieldError> errors = validator.validate(spec);

    assertThat(errors).hasSize(2);
  }
}
