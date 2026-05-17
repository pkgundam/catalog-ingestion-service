package com.aisre.catalog.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aisre.catalog.integration.AbstractIntegrationTest;
import com.aisre.catalog.mapping.MappingRepository;
import com.aisre.catalog.mapping.MappingVersionRepository;
import com.aisre.catalog.supplier.SupplierRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@AutoConfigureMockMvc
class IngestionControllerIT extends AbstractIntegrationTest {

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper objectMapper;
  @Autowired private IngestionJobRepository jobRepository;
  @Autowired private MappingRepository mappingRepository;
  @Autowired private MappingVersionRepository versionRepository;
  @Autowired private SupplierRepository supplierRepository;

  private long supplierId;
  private long mappingId;

  private static final String SPEC_JSON =
      """
      { "rules": [{ "source": "sku", "target": "productId", "required": true }],
        "allowedCategories": [] }
      """;

  @BeforeEach
  void setUp() throws Exception {
    // mapping_version_id FK has no CASCADE — jobs must go first
    jobRepository.deleteAll();
    versionRepository.deleteAll();
    mappingRepository.deleteAll();
    supplierRepository.deleteAll();

    MvcResult sr =
        mockMvc
            .perform(
                post("/suppliers")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"code\":\"ing-sup-001\",\"name\":\"Ingestion Supplier\"}"))
            .andReturn();
    supplierId = objectMapper.readTree(sr.getResponse().getContentAsString()).get("id").asLong();

    MvcResult mr =
        mockMvc
            .perform(
                post("/mappings")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        { "supplierId": %d, "name": "Ingestion Mapping", "spec": %s }
                        """
                            .formatted(supplierId, SPEC_JSON)))
            .andReturn();
    mappingId = objectMapper.readTree(mr.getResponse().getContentAsString()).get("id").asLong();
  }

  @Test
  void postIngestion_validFile_returns202AndPending() throws Exception {
    MockMultipartFile file =
        new MockMultipartFile(
            "file", "catalog.csv", "text/csv", "sku,name\nSKU-001,Widget".getBytes());

    mockMvc
        .perform(
            multipart("/ingestions")
                .file(file)
                .param("supplierId", String.valueOf(supplierId))
                .param("mappingId", String.valueOf(mappingId)))
        .andExpect(status().isAccepted())
        .andExpect(jsonPath("$.id").isNumber())
        .andExpect(jsonPath("$.status").value("PENDING"));

    assertThat(jobRepository.findAll()).hasSize(1);
  }

  @Test
  void postIngestion_unknownSupplier_returns400() throws Exception {
    MockMultipartFile file =
        new MockMultipartFile("file", "catalog.csv", "text/csv", "sku\nSKU-001".getBytes());

    mockMvc
        .perform(
            multipart("/ingestions")
                .file(file)
                .param("supplierId", "99999")
                .param("mappingId", String.valueOf(mappingId)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errorCode").value("SUPPLIER_NOT_FOUND"));
  }

  @Test
  void postIngestion_unknownMapping_returns400() throws Exception {
    MockMultipartFile file =
        new MockMultipartFile("file", "catalog.csv", "text/csv", "sku\nSKU-001".getBytes());

    mockMvc
        .perform(
            multipart("/ingestions")
                .file(file)
                .param("supplierId", String.valueOf(supplierId))
                .param("mappingId", "99999"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errorCode").value("MAPPING_NOT_FOUND"));
  }
}
