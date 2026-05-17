package com.aisre.catalog.mapping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
class MappingControllerIT extends AbstractIntegrationTest {

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper objectMapper;
  @Autowired private MappingRepository mappingRepository;
  @Autowired private MappingVersionRepository versionRepository;
  @Autowired private SupplierRepository supplierRepository;

  private Long supplierId;

  private static final String SPEC_JSON =
      """
      {
        "rules": [
          { "source": "vendor.sku",   "target": "productId", "required": true },
          { "source": "vendor.cost",  "target": "price",     "required": true, "transform": "parsePrice" }
        ],
        "allowedCategories": ["APPAREL", "ELECTRONICS"]
      }
      """;

  @BeforeEach
  void setUp() {
    versionRepository.deleteAll();
    mappingRepository.deleteAll();
    supplierRepository.deleteAll();

    Supplier supplier = new Supplier();
    supplier.setCode("sup-map-001");
    supplier.setName("Map Supplier");
    supplier.setActive(true);
    supplierId = supplierRepository.save(supplier).getId();
  }

  @Test
  void postMapping_createsWithV1Active() throws Exception {
    String body =
        """
        { "supplierId": %d, "name": "Test Mapping", "spec": %s }
        """
            .formatted(supplierId, SPEC_JSON);

    mockMvc
        .perform(post("/mappings").contentType(MediaType.APPLICATION_JSON).content(body))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").isNumber())
        .andExpect(jsonPath("$.supplierId").value(supplierId))
        .andExpect(jsonPath("$.name").value("Test Mapping"))
        .andExpect(jsonPath("$.active").value(true))
        .andExpect(jsonPath("$.versions.length()").value(1))
        .andExpect(jsonPath("$.versions[0].version").value(1))
        .andExpect(jsonPath("$.versions[0].active").value(true))
        .andExpect(jsonPath("$.versions[0].spec.rules.length()").value(2));

    assertThat(mappingRepository.findAll()).hasSize(1);
    assertThat(versionRepository.findAll()).hasSize(1);
  }

  @Test
  void postMapping_unknownSupplier_returns404() throws Exception {
    String body =
        """
        { "supplierId": 99999, "name": "Bad Mapping", "spec": %s }
        """
            .formatted(SPEC_JSON);

    mockMvc
        .perform(post("/mappings").contentType(MediaType.APPLICATION_JSON).content(body))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.errorCode").value("SUPPLIER_NOT_FOUND"));
  }

  @Test
  void postMapping_malformedSpec_returns400() throws Exception {
    String body =
        """
        { "supplierId": %d, "name": "Bad Spec", "spec": "not-an-object" }
        """
            .formatted(supplierId);

    mockMvc
        .perform(post("/mappings").contentType(MediaType.APPLICATION_JSON).content(body))
        .andExpect(status().isBadRequest());
  }

  @Test
  void getMappings_filterBySupplierId() throws Exception {
    // Create mapping for our supplier
    String body =
        """
        { "supplierId": %d, "name": "M1", "spec": %s }
        """
            .formatted(supplierId, SPEC_JSON);
    mockMvc
        .perform(post("/mappings").contentType(MediaType.APPLICATION_JSON).content(body))
        .andExpect(status().isCreated());

    // Create another supplier and a mapping for them
    Supplier other = new Supplier();
    other.setCode("sup-other");
    other.setName("Other Supplier");
    other.setActive(true);
    Long otherId = supplierRepository.save(other).getId();

    String body2 =
        """
        { "supplierId": %d, "name": "M2", "spec": %s }
        """
            .formatted(otherId, SPEC_JSON);
    mockMvc
        .perform(post("/mappings").contentType(MediaType.APPLICATION_JSON).content(body2))
        .andExpect(status().isCreated());

    // Filter by supplierId should return only 1
    mockMvc
        .perform(get("/mappings?supplierId=" + supplierId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].supplierId").value(supplierId));

    // No filter returns both
    mockMvc
        .perform(get("/mappings"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(2));
  }

  @Test
  void getMappingById_returnsWithVersionList() throws Exception {
    String body =
        """
        { "supplierId": %d, "name": "Versioned", "spec": %s }
        """
            .formatted(supplierId, SPEC_JSON);

    MvcResult result =
        mockMvc
            .perform(post("/mappings").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated())
            .andReturn();

    String responseBody = result.getResponse().getContentAsString();
    long mappingId = objectMapper.readTree(responseBody).get("id").asLong();

    mockMvc
        .perform(get("/mappings/" + mappingId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(mappingId))
        .andExpect(jsonPath("$.versions.length()").value(1))
        .andExpect(jsonPath("$.versions[0].active").value(true));
  }

  @Test
  void getMappingById_notFound_returns404() throws Exception {
    mockMvc
        .perform(get("/mappings/99999"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.errorCode").value("MAPPING_NOT_FOUND"));
  }
}
