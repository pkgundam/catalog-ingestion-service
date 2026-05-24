package com.aisre.catalog.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aisre.catalog.integration.AbstractIntegrationTest;
import com.aisre.catalog.mapping.MappingRepository;
import com.aisre.catalog.mapping.MappingVersionRepository;
import com.aisre.catalog.product.ProductRepository;
import com.aisre.catalog.supplier.SupplierRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@AutoConfigureMockMvc
class IngestionWorkerPriceParseNullIT extends AbstractIntegrationTest {

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper objectMapper;
  @Autowired private IngestionJobRepository jobRepository;
  @Autowired private ValidationErrorRepository errorRepository;
  @Autowired private ProductRepository productRepository;
  @Autowired private MappingRepository mappingRepository;
  @Autowired private MappingVersionRepository versionRepository;
  @Autowired private SupplierRepository supplierRepository;

  private long supplierId;
  private long mappingId;

  private static final String SPEC_JSON =
      """
      {
        "rules": [
          { "source": "sku",      "target": "productId", "required": true },
          { "source": "title",    "target": "name",      "required": true },
          { "source": "price",    "target": "price",     "required": false, "transform": "parsePrice" },
          { "source": "category", "target": "categoryId","required": true, "transform": "lookupCategory" }
        ],
        "allowedCategories": ["APPAREL", "ELECTRONICS"]
      }
      """;

  @BeforeEach
  void setUp() throws Exception {
    jobRepository.deleteAll();
    productRepository.deleteAll();
    versionRepository.deleteAll();
    mappingRepository.deleteAll();
    supplierRepository.deleteAll();

    MvcResult sr =
        mockMvc
            .perform(
                post("/suppliers")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"code\":\"wkr-sup-002\",\"name\":\"Worker Supplier\"}"))
            .andReturn();
    supplierId = objectMapper.readTree(sr.getResponse().getContentAsString()).get("id").asLong();

    MvcResult mr =
        mockMvc
            .perform(
                post("/mappings")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        { "supplierId": %d, "name": "Worker Mapping", "spec": %s }
                        """
                            .formatted(supplierId, SPEC_JSON)))
            .andReturn();
    mappingId = objectMapper.readTree(mr.getResponse().getContentAsString()).get("id").asLong();
  }

  @Test
  void worker_missingPriceColumn_reportsPriceParseFailed() throws Exception {
    String csv =
        """
        sku,title,category
        SKU-NULL,Widget Null,APPAREL
        """;
    long jobId = uploadCsv(csv);
    IngestionJob job = awaitCompletion(jobId);

    assertThat(job.getStatus()).isEqualTo(IngestionStatus.COMPLETED_WITH_ERRORS.name());
    assertThat(job.getTotalRows()).isEqualTo(1);
    assertThat(job.getSuccessCount()).isZero();
    assertThat(job.getErrorCount()).isEqualTo(1);
    assertThat(
            productRepository.search(null, supplierId, null, Pageable.unpaged()).getTotalElements())
        .isZero();

    var errors = errorRepository.findByIngestionJobIdOrderByRowNumberAsc(jobId, Pageable.unpaged());
    assertThat(errors).hasSize(1);
    assertThat(errors.getContent().get(0).getErrorCode()).isEqualTo("PRICE_PARSE_FAILED");
    assertThat(errors.getContent().get(0).getRowNumber()).isEqualTo(1);
  }

  private long uploadCsv(String csvContent) throws Exception {
    MockMultipartFile file =
        new MockMultipartFile(
            "file", "catalog.csv", "text/csv", csvContent.getBytes(StandardCharsets.UTF_8));

    MvcResult result =
        mockMvc
            .perform(
                multipart("/ingestions")
                    .file(file)
                    .param("supplierId", String.valueOf(supplierId))
                    .param("mappingId", String.valueOf(mappingId)))
            .andExpect(status().isAccepted())
            .andReturn();

    return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
  }

  private IngestionJob awaitCompletion(long jobId) throws InterruptedException {
    Instant deadline = Instant.now().plusSeconds(10);
    while (true) {
      Thread.sleep(200);
      IngestionJob job = jobRepository.findById(jobId).orElseThrow();
      String status = job.getStatus();
      if (!status.equals(IngestionStatus.PENDING.name())
          && !status.equals(IngestionStatus.RUNNING.name())) {
        return job;
      }
      if (Instant.now().isAfter(deadline)) {
        throw new AssertionError(
            "Job " + jobId + " did not complete within 10 seconds, status=" + status);
      }
    }
  }
}
