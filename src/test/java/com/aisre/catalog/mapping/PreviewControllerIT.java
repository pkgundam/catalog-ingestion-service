package com.aisre.catalog.mapping;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aisre.catalog.integration.AbstractIntegrationTest;
import com.aisre.catalog.supplier.Supplier;
import com.aisre.catalog.supplier.SupplierRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@AutoConfigureMockMvc
class PreviewControllerIT extends AbstractIntegrationTest {

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper objectMapper;
  @Autowired private MappingRepository mappingRepository;
  @Autowired private MappingVersionRepository versionRepository;
  @Autowired private SupplierRepository supplierRepository;

  private long mappingId;

  private static final String SPEC_JSON =
      """
      {
        "rules": [
          { "source": "vendor.sku",   "target": "productId",  "required": true },
          { "source": "vendor.title", "target": "name",        "required": true },
          { "source": "vendor.cost",  "target": "price",       "required": true,  "transform": "parsePrice" },
          { "source": "vendor.cat",   "target": "categoryId",  "required": true,  "transform": "lookupCategory" },
          { "source": "vendor.img",   "target": "media.primaryImage", "required": false }
        ],
        "allowedCategories": ["APPAREL", "ELECTRONICS"]
      }
      """;

  @BeforeEach
  void setUp() throws Exception {
    versionRepository.deleteAll();
    mappingRepository.deleteAll();
    supplierRepository.deleteAll();

    Supplier supplier = new Supplier();
    supplier.setCode("sup-preview-001");
    supplier.setName("Preview Supplier");
    supplier.setActive(true);
    long supplierId = supplierRepository.save(supplier).getId();

    String body =
        """
        { "supplierId": %d, "name": "Preview Mapping", "spec": %s }
        """
            .formatted(supplierId, SPEC_JSON);

    MvcResult result =
        mockMvc
            .perform(post("/mappings").contentType(MediaType.APPLICATION_JSON).content(body))
            .andReturn();

    mappingId = objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
  }

  @Test
  void preview_wellFormedRow_returnsCanonicalProduct() throws Exception {
    String body =
        """
        { "row": {
            "vendor.sku":   "SKU-001",
            "vendor.title": "Widget",
            "vendor.cost":  "19.99",
            "vendor.cat":   "apparel",
            "vendor.img":   "https://img.example.com/1.jpg"
        }}
        """;

    mockMvc
        .perform(
            post("/mappings/" + mappingId + "/preview")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.errors").isEmpty())
        .andExpect(jsonPath("$.product.productId").value("SKU-001"))
        .andExpect(jsonPath("$.product.name").value("Widget"))
        .andExpect(jsonPath("$.product.price").value("19.99"))
        .andExpect(jsonPath("$.product.categoryId").value("APPAREL"))
        .andExpect(jsonPath("$.product.media.primaryImage").value("https://img.example.com/1.jpg"));
  }

  @Test
  void preview_badPrice_returnsPriceParseError() throws Exception {
    String body =
        """
        { "row": {
            "vendor.sku":   "SKU-002",
            "vendor.title": "Widget",
            "vendor.cost":  "not-a-price",
            "vendor.cat":   "ELECTRONICS"
        }}
        """;

    mockMvc
        .perform(
            post("/mappings/" + mappingId + "/preview")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.errors.length()").value(1))
        .andExpect(jsonPath("$.errors[0].errorCode").value("PRICE_PARSE_FAILED"))
        .andExpect(jsonPath("$.errors[0].fieldPath").value("price"));
  }

  @Test
  void preview_unknownCategory_returnsUnknownCategoryError() throws Exception {
    String body =
        """
        { "row": {
            "vendor.sku":   "SKU-003",
            "vendor.title": "Widget",
            "vendor.cost":  "9.99",
            "vendor.cat":   "FURNITURE"
        }}
        """;

    mockMvc
        .perform(
            post("/mappings/" + mappingId + "/preview")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.errors.length()").value(1))
        .andExpect(jsonPath("$.errors[0].errorCode").value("UNKNOWN_CATEGORY"))
        .andExpect(jsonPath("$.errors[0].fieldPath").value("categoryId"));
  }

  @Test
  void preview_missingRequiredField_returnsMissingError() throws Exception {
    String body =
        """
        { "row": {
            "vendor.title": "Widget",
            "vendor.cost":  "5.00",
            "vendor.cat":   "APPAREL"
        }}
        """;
    // vendor.sku absent → MISSING_REQUIRED_FIELD for productId

    mockMvc
        .perform(
            post("/mappings/" + mappingId + "/preview")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.errors.length()").value(1))
        .andExpect(jsonPath("$.errors[0].errorCode").value("MISSING_REQUIRED_FIELD"))
        .andExpect(jsonPath("$.errors[0].fieldPath").value("productId"));
  }

  @Test
  void preview_mappingNotFound_returns404() throws Exception {
    String body =
        """
        { "row": { "vendor.sku": "SKU-X" } }
        """;

    mockMvc
        .perform(
            post("/mappings/99999/preview").contentType(MediaType.APPLICATION_JSON).content(body))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.errorCode").value("MAPPING_NOT_FOUND"));
  }
}
