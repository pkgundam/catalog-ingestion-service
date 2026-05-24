package com.aisre.catalog.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aisre.catalog.common.errors.ErrorCode;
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
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@AutoConfigureMockMvc
class IngestionFailureIT extends AbstractIntegrationTest {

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
          { "source": "sku",      "target": "productId",          "required": true },
          { "source": "title",    "target": "name",               "required": true },
          { "source": "price",    "target": "price",              "required": true, "transform": "parsePrice" },
          { "source": "category", "target": "categoryId",         "required": true, "transform": "lookupCategory" },
          { "source": "image",    "target": "media.primaryImage", "required": false }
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
                    .content("{\"code\":\"fail-sup-001\",\"name\":\"Failure Supplier\"}"))
            .andReturn();
    supplierId = objectMapper.readTree(sr.getResponse().getContentAsString()).get("id").asLong();

    MvcResult mr =
        mockMvc
            .perform(
                post("/mappings")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        { "supplierId": %d, "name": "Failure Mapping", "spec": %s }
                        """
                            .formatted(supplierId, SPEC_JSON)))
            .andReturn();
    mappingId = objectMapper.readTree(mr.getResponse().getContentAsString()).get("id").asLong();
  }

  @Test
  void failure_missingRequiredField_recordsMissingFieldError() throws Exception {
    String csv =
        """
        title,price,category,image
        Widget Without SKU,19.99,APPAREL,https://img.example.com/1.jpg
        """;
    long jobId = uploadCsv(csv, null);
    IngestionJob job = awaitCompletion(jobId);

    assertThat(job.getStatus()).isEqualTo(IngestionStatus.COMPLETED_WITH_ERRORS.name());
    assertThat(job.getErrorCount()).isEqualTo(1);
    var errors =
        errorRepository.findByIngestionJobIdOrderByRowNumberAsc(
            jobId, org.springframework.data.domain.Pageable.unpaged());
    assertThat(errors.getContent().get(0).getErrorCode())
        .isEqualTo(ErrorCode.MISSING_REQUIRED_FIELD.name());
  }

  @Test
  void failure_nullImage_recordsNullImageError() throws Exception {
    String csv =
        """
        sku,title,price,category,image
        SKU-001,Widget,19.99,APPAREL,
        """;
    long jobId = uploadCsv(csv, null);
    IngestionJob job = awaitCompletion(jobId);

    assertThat(job.getStatus()).isEqualTo(IngestionStatus.COMPLETED_WITH_ERRORS.name());
    assertThat(job.getErrorCount()).isEqualTo(1);
    var errors =
        errorRepository.findByIngestionJobIdOrderByRowNumberAsc(
            jobId, org.springframework.data.domain.Pageable.unpaged());
    assertThat(errors.getContent().get(0).getErrorCode()).isEqualTo(ErrorCode.NULL_IMAGE.name());
  }

  @Test
  void failure_badPrice_recordsPriceParseError() throws Exception {
    String csv =
        """
        sku,title,price,category,image
        SKU-001,Widget,not-a-price,APPAREL,https://img.example.com/1.jpg
        """;
    long jobId = uploadCsv(csv, null);
    IngestionJob job = awaitCompletion(jobId);

    assertThat(job.getStatus()).isEqualTo(IngestionStatus.COMPLETED_WITH_ERRORS.name());
    var errors =
        errorRepository.findByIngestionJobIdOrderByRowNumberAsc(
            jobId, org.springframework.data.domain.Pageable.unpaged());
    assertThat(
            errors.getContent().stream()
                .anyMatch(e -> e.getErrorCode().equals(ErrorCode.PRICE_PARSE_FAILED.name())))
        .isTrue();
  }

  @Test
  void failure_unknownCategory_recordsUnknownCategoryError() throws Exception {
    String csv =
        """
        sku,title,price,category,image
        SKU-001,Widget,19.99,FURNITURE,https://img.example.com/1.jpg
        """;
    long jobId = uploadCsv(csv, null);
    IngestionJob job = awaitCompletion(jobId);

    assertThat(job.getStatus()).isEqualTo(IngestionStatus.COMPLETED_WITH_ERRORS.name());
    var errors =
        errorRepository.findByIngestionJobIdOrderByRowNumberAsc(
            jobId, org.springframework.data.domain.Pageable.unpaged());
    assertThat(
            errors.getContent().stream()
                .anyMatch(e -> e.getErrorCode().equals(ErrorCode.UNKNOWN_CATEGORY.name())))
        .isTrue();
  }

  @Test
  void failure_duplicateSku_recordsDuplicateSkuError() throws Exception {
    String csv =
        """
        sku,title,price,category,image
        SKU-001,Widget One,19.99,APPAREL,https://img.example.com/1.jpg
        SKU-001,Widget Dupe,9.99,ELECTRONICS,https://img.example.com/2.jpg
        """;
    long jobId = uploadCsv(csv, null);
    IngestionJob job = awaitCompletion(jobId);

    assertThat(job.getStatus()).isEqualTo(IngestionStatus.COMPLETED_WITH_ERRORS.name());
    assertThat(job.getSuccessCount()).isEqualTo(1);
    assertThat(job.getErrorCount()).isEqualTo(1);
    var errors =
        errorRepository.findByIngestionJobIdOrderByRowNumberAsc(
            jobId, org.springframework.data.domain.Pageable.unpaged());
    assertThat(errors.getContent().get(0).getErrorCode()).isEqualTo(ErrorCode.DUPLICATE_SKU.name());
  }

  @Test
  void failure_bogusMappingVersion_jobFailed() throws Exception {
    String csv =
        """
        sku,title,price,category,image
        SKU-001,Widget,19.99,APPAREL,https://img.example.com/1.jpg
        """;
    long jobId = uploadCsv(csv, "bogusMappingVersion");
    IngestionJob job = awaitCompletion(jobId);

    assertThat(job.getStatus()).isEqualTo(IngestionStatus.FAILED.name());
  }

  @Test
  void failure_unsupportedFormat_jobFailed() throws Exception {
    String csv =
        """
        sku,title,price,category,image
        SKU-001,Widget,19.99,APPAREL,https://img.example.com/1.jpg
        """;
    long jobId = uploadCsv(csv, "unsupportedFormat");
    IngestionJob job = awaitCompletion(jobId);

    assertThat(job.getStatus()).isEqualTo(IngestionStatus.FAILED.name());
  }

  @Test
  void duplicateSku_isSkippedWithoutError() throws Exception {
    String csv =
        """
        sku,title,price,category,image
        SKU-001,Widget One,19.99,APPAREL,https://img.example.com/1.jpg
        SKU-001,Widget Dupe,9.99,ELECTRONICS,https://img.example.com/2.jpg
        """;
    long jobId = uploadCsv(csv, null);
    IngestionJob job = awaitCompletion(jobId);

    assertThat(job.getStatus()).isEqualTo(IngestionStatus.COMPLETED.name());
    assertThat(job.getTotalRows()).isEqualTo(2);
    assertThat(job.getSuccessCount()).isEqualTo(1);
    assertThat(job.getErrorCount()).isZero();
    var errors =
        errorRepository.findByIngestionJobIdOrderByRowNumberAsc(
            jobId, org.springframework.data.domain.Pageable.unpaged());
    assertThat(errors.getContent()).isEmpty();
  }

  private long uploadCsv(String csvContent, String simulate) throws Exception {
    MockMultipartFile file =
        new MockMultipartFile(
            "file", "catalog.csv", "text/csv", csvContent.getBytes(StandardCharsets.UTF_8));

    var request =
        multipart("/ingestions")
            .file(file)
            .param("supplierId", String.valueOf(supplierId))
            .param("mappingId", String.valueOf(mappingId));
    if (simulate != null) {
      request = request.param("simulate", simulate);
    }

    MvcResult result = mockMvc.perform(request).andExpect(status().isAccepted()).andReturn();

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
