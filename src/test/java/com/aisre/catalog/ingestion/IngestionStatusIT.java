package com.aisre.catalog.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@AutoConfigureMockMvc
class IngestionStatusIT extends AbstractIntegrationTest {

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper objectMapper;
  @Autowired private IngestionJobRepository jobRepository;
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
          { "source": "sku",   "target": "productId", "required": true },
          { "source": "title", "target": "name",      "required": true },
          { "source": "price", "target": "price",     "required": true, "transform": "parsePrice" },
          { "source": "cat",   "target": "categoryId","required": true, "transform": "lookupCategory" }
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
                    .content("{\"code\":\"sts-sup-001\",\"name\":\"Status Supplier\"}"))
            .andReturn();
    supplierId = objectMapper.readTree(sr.getResponse().getContentAsString()).get("id").asLong();

    MvcResult mr =
        mockMvc
            .perform(
                post("/mappings")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        { "supplierId": %d, "name": "Status Mapping", "spec": %s }
                        """
                            .formatted(supplierId, SPEC_JSON)))
            .andReturn();
    mappingId = objectMapper.readTree(mr.getResponse().getContentAsString()).get("id").asLong();
  }

  @Test
  void getStatus_returnsJobWithCounts() throws Exception {
    long jobId = uploadAndAwait("sku,title,price,cat\nSKU-001,Widget,9.99,APPAREL\n");

    mockMvc
        .perform(get("/ingestions/" + jobId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(jobId))
        .andExpect(jsonPath("$.status").value(IngestionStatus.COMPLETED.name()))
        .andExpect(jsonPath("$.totalRows").value(1))
        .andExpect(jsonPath("$.successCount").value(1))
        .andExpect(jsonPath("$.errorCount").value(0))
        .andExpect(jsonPath("$.startedAt").isNotEmpty())
        .andExpect(jsonPath("$.completedAt").isNotEmpty());
  }

  @Test
  void getStatus_notFound_returns404() throws Exception {
    mockMvc
        .perform(get("/ingestions/99999"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.errorCode").value("INGESTION_NOT_FOUND"));
  }

  @Test
  void getErrors_paginatesCorrectly() throws Exception {
    // Upload a CSV with 3 bad rows
    String csv =
        """
        sku,title,price,cat
        ,Bad1,9.99,APPAREL
        ,Bad2,9.99,APPAREL
        ,Bad3,9.99,APPAREL
        """;
    long jobId = uploadAndAwait(csv);

    // Page 0, size 2 → 2 errors
    mockMvc
        .perform(get("/ingestions/" + jobId + "/errors?page=0&size=2"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content.length()").value(2))
        .andExpect(jsonPath("$.totalElements").value(3))
        .andExpect(jsonPath("$.content[0].errorCode").value("MISSING_REQUIRED_FIELD"));

    // Page 1, size 2 → 1 error
    mockMvc
        .perform(get("/ingestions/" + jobId + "/errors?page=1&size=2"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content.length()").value(1));
  }

  @Test
  void retry_runningJob_returns409() throws Exception {
    // Wait for the async worker to finish first, otherwise it races with our
    // explicit setStatus(RUNNING) below and may overwrite it with COMPLETED
    // by the time the retry endpoint reads the job.
    long jobId = uploadAndAwait("sku,title,price,cat\nSKU-001,Widget,9.99,APPAREL\n");

    // Now force the (terminal) job back to RUNNING to test the conflict.
    IngestionJob job = jobRepository.findById(jobId).orElseThrow();
    job.setStatus(IngestionStatus.RUNNING.name());
    jobRepository.save(job);

    mockMvc
        .perform(post("/ingestions/" + jobId + "/retry"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.errorCode").value("INGESTION_NOT_RETRYABLE"));
  }

  @Test
  void retry_completedJob_createsNewJob() throws Exception {
    long jobId = uploadAndAwait("sku,title,price,cat\nSKU-001,Widget,9.99,APPAREL\n");

    MvcResult result =
        mockMvc
            .perform(post("/ingestions/" + jobId + "/retry"))
            .andExpect(status().isAccepted())
            .andExpect(jsonPath("$.id").isNumber())
            .andExpect(jsonPath("$.status").value("PENDING"))
            .andReturn();

    long retryJobId =
        objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    assertThat(retryJobId).isNotEqualTo(jobId);

    IngestionJob retryJob = awaitCompletion(retryJobId);
    assertThat(retryJob.getStatus()).isEqualTo(IngestionStatus.COMPLETED.name());
    assertThat(retryJob.getCorrelationId()).contains("-retry-");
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

  private long uploadAndAwait(String csvContent) throws Exception {
    long jobId = uploadCsv(csvContent);
    awaitCompletion(jobId);
    return jobId;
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
