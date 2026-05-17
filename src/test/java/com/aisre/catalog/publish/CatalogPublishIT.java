package com.aisre.catalog.publish;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aisre.catalog.common.errors.ErrorCode;
import com.aisre.catalog.integration.AbstractIntegrationTest;
import com.aisre.catalog.product.ProductRepository;
import com.aisre.catalog.product.ProductUpsertDao;
import com.aisre.catalog.product.ProductUpsertRequest;
import com.aisre.catalog.supplier.SupplierRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@AutoConfigureMockMvc
class CatalogPublishIT extends AbstractIntegrationTest {

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper objectMapper;
  @Autowired private CatalogPublishJobRepository jobRepository;
  @Autowired private ProductRepository productRepository;
  @Autowired private ProductUpsertDao upsertDao;
  @Autowired private SupplierRepository supplierRepository;

  private long supplierId;

  @BeforeEach
  void setUp() throws Exception {
    jobRepository.deleteAll();
    productRepository.deleteAll();
    supplierRepository.deleteAll();

    MvcResult sr =
        mockMvc
            .perform(
                post("/suppliers")
                    .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                    .content("{\"code\":\"pub-sup-001\",\"name\":\"Publish Supplier\"}"))
            .andReturn();
    supplierId = objectMapper.readTree(sr.getResponse().getContentAsString()).get("id").asLong();

    upsertProduct("PROD-001", "Widget A");
    upsertProduct("PROD-002", "Widget B");
    upsertProduct("PROD-003", "Widget C");
  }

  @Test
  void happyPath_jobCompletesWithAllProductsPublished() throws Exception {
    MvcResult result =
        mockMvc
            .perform(post("/catalog/publish"))
            .andExpect(status().isAccepted())
            .andExpect(jsonPath("$.id").isNumber())
            .andExpect(jsonPath("$.status").value("PENDING"))
            .andReturn();

    long jobId =
        objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();

    CatalogPublishJob job = awaitTerminal(jobId);
    assertThat(job.getStatus()).isEqualTo(CatalogPublishStatus.COMPLETED.name());
    assertThat(job.getTotalProducts()).isEqualTo(3);
    assertThat(job.getPublishedCount()).isEqualTo(3);

    mockMvc
        .perform(get("/catalog/publish/" + jobId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("COMPLETED"))
        .andExpect(jsonPath("$.totalProducts").value(3))
        .andExpect(jsonPath("$.publishedCount").value(3))
        .andExpect(jsonPath("$.startedAt").isNotEmpty())
        .andExpect(jsonPath("$.completedAt").isNotEmpty());
  }

  @Test
  void simulateTimeout_jobFailsWithPublishTimeoutErrorCode() throws Exception {
    MvcResult result =
        mockMvc
            .perform(post("/catalog/publish?simulate=timeout"))
            .andExpect(status().isAccepted())
            .andReturn();

    long jobId =
        objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();

    CatalogPublishJob job = awaitTerminal(jobId);
    assertThat(job.getStatus()).isEqualTo(CatalogPublishStatus.FAILED.name());
    assertThat(job.getErrorCode()).isEqualTo(ErrorCode.PUBLISH_TIMEOUT.name());

    mockMvc
        .perform(get("/catalog/publish/" + jobId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("FAILED"))
        .andExpect(jsonPath("$.errorCode").value("PUBLISH_TIMEOUT"))
        .andExpect(jsonPath("$.completedAt").isNotEmpty());
  }

  private void upsertProduct(String productId, String name) {
    upsertDao.upsert(
        new ProductUpsertRequest(
            productId,
            supplierId,
            null,
            name,
            null,
            new BigDecimal("9.99"),
            "USD",
            "APPAREL",
            null,
            Map.of(),
            "ACTIVE"));
  }

  private CatalogPublishJob awaitTerminal(long jobId) throws InterruptedException {
    Instant deadline = Instant.now().plusSeconds(10);
    while (true) {
      Thread.sleep(200);
      CatalogPublishJob job = jobRepository.findById(jobId).orElseThrow();
      String status = job.getStatus();
      if (!status.equals(CatalogPublishStatus.PENDING.name())
          && !status.equals(CatalogPublishStatus.RUNNING.name())) {
        return job;
      }
      if (Instant.now().isAfter(deadline)) {
        throw new AssertionError(
            "Publish job " + jobId + " did not reach terminal state within 10s, status=" + status);
      }
    }
  }
}
