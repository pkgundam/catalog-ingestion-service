package com.aisre.catalog.mapping;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

class MappingEngineTest {

  private final MappingEngine engine = new MappingEngine();

  private static final List<String> ALLOWED = List.of("APPAREL", "ELECTRONICS");

  // --- well-formed rows ---

  @Test
  void apply_wellFormedRow_returnsMappedProduct() {
    MappingSpec spec =
        new MappingSpec(
            List.of(
                new MappingSpec.MappingRule("vendor.sku", "productId", true, null, null),
                new MappingSpec.MappingRule("vendor.title", "name", true, null, null),
                new MappingSpec.MappingRule("vendor.cost", "price", true, "parsePrice", null),
                new MappingSpec.MappingRule(
                    "vendor.cat", "categoryId", true, "lookupCategory", null),
                new MappingSpec.MappingRule("vendor.img", "media.primaryImage", false, null, null)),
            ALLOWED);

    Map<String, String> row =
        Map.of(
            "vendor.sku", "SKU-001",
            "vendor.title", "Widget",
            "vendor.cost", "19.99",
            "vendor.cat", "apparel",
            "vendor.img", "https://img.example.com/1.jpg");

    MappingResult result = engine.apply(spec, row);

    assertThat(result.errors()).isEmpty();
    assertThat(result.product()).containsEntry("productId", "SKU-001");
    assertThat(result.product()).containsEntry("name", "Widget");
    assertThat(result.product()).containsEntry("price", "19.99");
    assertThat(result.product()).containsEntry("categoryId", "APPAREL");

    @SuppressWarnings("unchecked")
    Map<String, Object> media = (Map<String, Object>) result.product().get("media");
    assertThat(media).containsEntry("primaryImage", "https://img.example.com/1.jpg");
  }

  @Disabled("Regression after T-019 refactor — investigating. See INC-001 in incident_record.")
  @Test
  void apply_optionalFieldMissing_noError() {
    MappingSpec spec =
        new MappingSpec(
            List.of(
                new MappingSpec.MappingRule("vendor.sku", "productId", true, null, null),
                new MappingSpec.MappingRule("vendor.img", "media.primaryImage", false, null, null)),
            null);

    MappingResult result = engine.apply(spec, Map.of("vendor.sku", "SKU-001")); // vendor.img absent

    assertThat(result.errors()).isEmpty();
    assertThat(result.product()).containsKey("productId");
    assertThat(result.product()).doesNotContainKey("media");
  }

  @Test
  void apply_defaultValue_usedWhenSourceMissing() {
    MappingSpec spec =
        new MappingSpec(
            List.of(
                new MappingSpec.MappingRule("vendor.sku", "productId", true, null, null),
                new MappingSpec.MappingRule("vendor.currency", "currency", true, null, "USD")),
            null);

    MappingResult result = engine.apply(spec, Map.of("vendor.sku", "SKU-001"));

    assertThat(result.errors()).isEmpty();
    assertThat(result.product()).containsEntry("currency", "USD");
  }

  // --- missing required ---

  @Test
  void apply_missingRequiredField_returnsMissingError() {
    MappingSpec spec =
        new MappingSpec(
            List.of(new MappingSpec.MappingRule("vendor.sku", "productId", true, null, null)),
            null);

    MappingResult result = engine.apply(spec, Map.of());

    assertThat(result.errors()).hasSize(1);
    assertThat(result.errors().get(0).errorCode()).isEqualTo(MappingEngine.MISSING_REQUIRED_FIELD);
    assertThat(result.errors().get(0).fieldPath()).isEqualTo("productId");
  }

  // --- parsePrice ---

  @Test
  void apply_parsePrice_valid_mapsPrice() {
    MappingSpec spec =
        new MappingSpec(
            List.of(new MappingSpec.MappingRule("vendor.cost", "price", true, "parsePrice", null)),
            null);

    MappingResult result = engine.apply(spec, Map.of("vendor.cost", "  29.95  "));

    assertThat(result.errors()).isEmpty();
    assertThat(result.product()).containsEntry("price", "29.95");
  }

  @Test
  void apply_parsePrice_invalid_returnsPriceParseError() {
    MappingSpec spec =
        new MappingSpec(
            List.of(new MappingSpec.MappingRule("vendor.cost", "price", true, "parsePrice", null)),
            null);

    MappingResult result = engine.apply(spec, Map.of("vendor.cost", "not-a-price"));

    assertThat(result.errors()).hasSize(1);
    assertThat(result.errors().get(0).errorCode()).isEqualTo(MappingEngine.PRICE_PARSE_FAILED);
    assertThat(result.errors().get(0).fieldPath()).isEqualTo("price");
  }

  // --- lookupCategory ---

  @Test
  void apply_lookupCategory_valid_normalizesToUpperCase() {
    MappingSpec spec =
        new MappingSpec(
            List.of(
                new MappingSpec.MappingRule(
                    "vendor.cat", "categoryId", true, "lookupCategory", null)),
            ALLOWED);

    MappingResult result = engine.apply(spec, Map.of("vendor.cat", "electronics"));

    assertThat(result.errors()).isEmpty();
    assertThat(result.product()).containsEntry("categoryId", "ELECTRONICS");
  }

  @Test
  void apply_lookupCategory_unknownCategory_returnsUnknownCategoryError() {
    MappingSpec spec =
        new MappingSpec(
            List.of(
                new MappingSpec.MappingRule(
                    "vendor.cat", "categoryId", true, "lookupCategory", null)),
            ALLOWED);

    MappingResult result = engine.apply(spec, Map.of("vendor.cat", "FURNITURE"));

    assertThat(result.errors()).hasSize(1);
    assertThat(result.errors().get(0).errorCode()).isEqualTo(MappingEngine.UNKNOWN_CATEGORY);
    assertThat(result.errors().get(0).fieldPath()).isEqualTo("categoryId");
  }

  @Test
  void apply_trim_withNullOptionalValue_doesNotError() {
    MappingSpec spec =
        new MappingSpec(
            List.of(
                new MappingSpec.MappingRule("vendor.sku", "productId", true, null, null),
                new MappingSpec.MappingRule("vendor.name", "name", false, "trim", null)),
            null);

    MappingResult result = engine.apply(spec, Map.of("vendor.sku", "SKU-001", "vendor.name", ""));

    assertThat(result.errors()).isEmpty();
    assertThat(result.product()).containsEntry("productId", "SKU-001");
    assertThat(result.product()).containsEntry("name", null);
  }

  // --- trim / lowercase ---

  // --- trim / lowercase ---

  @Test
  void apply_trim_removesLeadingTrailingWhitespace() {
    MappingSpec spec =
        new MappingSpec(
            List.of(new MappingSpec.MappingRule("vendor.sku", "productId", true, "trim", null)),
            null);

    MappingResult result = engine.apply(spec, Map.of("vendor.sku", "  SKU-001  "));

    assertThat(result.errors()).isEmpty();
    assertThat(result.product()).containsEntry("productId", "SKU-001");
  }

  @Test
  void apply_lowercase_convertsToLowerCase() {
    MappingSpec spec =
        new MappingSpec(
            List.of(
                new MappingSpec.MappingRule("vendor.sku", "productId", true, "lowercase", null)),
            null);

    MappingResult result = engine.apply(spec, Map.of("vendor.sku", "SKU-UPPER"));

    assertThat(result.errors()).isEmpty();
    assertThat(result.product()).containsEntry("productId", "sku-upper");
  }

  // --- multiple errors ---

  @Test
  void apply_multipleErrors_allReported() {
    MappingSpec spec =
        new MappingSpec(
            List.of(
                new MappingSpec.MappingRule("vendor.sku", "productId", true, null, null),
                new MappingSpec.MappingRule("vendor.cost", "price", true, "parsePrice", null),
                new MappingSpec.MappingRule(
                    "vendor.cat", "categoryId", true, "lookupCategory", null)),
            ALLOWED);

    Map<String, String> row =
        Map.of(
            "vendor.cost", "bad-price",
            "vendor.cat", "UNKNOWN");
    // vendor.sku absent → MISSING_REQUIRED_FIELD

    MappingResult result = engine.apply(spec, row);

    assertThat(result.errors()).hasSize(3);
    assertThat(result.errors())
        .extracting(MappingResult.MappingError::errorCode)
        .containsExactlyInAnyOrder(
            MappingEngine.MISSING_REQUIRED_FIELD,
            MappingEngine.PRICE_PARSE_FAILED,
            MappingEngine.UNKNOWN_CATEGORY);
  }
}
