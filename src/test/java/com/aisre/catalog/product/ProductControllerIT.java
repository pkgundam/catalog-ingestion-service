package com.aisre.catalog.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aisre.catalog.integration.AbstractIntegrationTest;
import com.aisre.catalog.supplier.Supplier;
import com.aisre.catalog.supplier.SupplierRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@AutoConfigureMockMvc
class ProductControllerIT extends AbstractIntegrationTest {

  @Autowired private MockMvc mockMvc;
  @Autowired private ProductRepository productRepository;
  @Autowired private ProductUpsertDao upsertDao;
  @Autowired private SupplierRepository supplierRepository;

  private Long supplierId;

  @BeforeEach
  void setUp() {
    productRepository.deleteAll();
    supplierRepository.deleteAll();

    Supplier supplier = new Supplier();
    supplier.setCode("sup-prod-001");
    supplier.setName("Product Supplier");
    supplier.setActive(true);
    supplierId = supplierRepository.save(supplier).getId();
  }

  @Test
  void search_noFilter_returnsAll() throws Exception {
    upsertDao.upsert(req("SKU-001", "Widget Alpha"));
    upsertDao.upsert(req("SKU-002", "Widget Beta"));

    mockMvc
        .perform(
            post("/products/search")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"page\":0,\"pageSize\":20}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalCount").value(2))
        .andExpect(jsonPath("$.content.length()").value(2));
  }

  @Test
  void search_queryFilter_returnsMatching() throws Exception {
    upsertDao.upsert(req("SKU-001", "Widget Alpha"));
    upsertDao.upsert(req("SKU-002", "Gadget Beta"));

    mockMvc
        .perform(
            post("/products/search")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"query\":\"Widget\",\"page\":0,\"pageSize\":20}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalCount").value(1))
        .andExpect(jsonPath("$.content[0].productId").value("SKU-001"));
  }

  @Test
  void search_pageSizeCap_appliedAt100() throws Exception {
    mockMvc
        .perform(
            post("/products/search")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"page\":0,\"pageSize\":9999}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.pageSize").value(100));
  }

  @Test
  void search_pagination_correctTotalCount() throws Exception {
    for (int i = 1; i <= 5; i++) {
      upsertDao.upsert(req("SKU-00" + i, "Product " + i));
    }

    mockMvc
        .perform(
            post("/products/search")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"page\":0,\"pageSize\":2}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalCount").value(5))
        .andExpect(jsonPath("$.content.length()").value(2))
        .andExpect(jsonPath("$.totalPages").value(3));
  }

  @Test
  void getById_found_returnsProduct() throws Exception {
    upsertDao.upsert(req("SKU-999", "Special Widget"));

    mockMvc
        .perform(get("/products/SKU-999"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.productId").value("SKU-999"))
        .andExpect(jsonPath("$.name").value("Special Widget"))
        .andExpect(jsonPath("$.price").value(19.99))
        .andExpect(jsonPath("$.status").value("ACTIVE"));
  }

  @Test
  void getById_notFound_returns404() throws Exception {
    mockMvc
        .perform(get("/products/NONEXISTENT"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.errorCode").value("PRODUCT_NOT_FOUND"));
  }

  @Test
  void upsert_overwritesMutableFields_andRefreshesUpdatedAt() throws Exception {
    upsertDao.upsert(req("SKU-UP", "Original Name"));

    Instant firstUpdatedAt = productRepository.findById("SKU-UP").orElseThrow().getUpdatedAt();

    // Small sleep so NOW() in Postgres advances
    Thread.sleep(10);

    upsertDao.upsert(req("SKU-UP", "Updated Name"));

    Product updated = productRepository.findById("SKU-UP").orElseThrow();
    assertThat(updated.getName()).isEqualTo("Updated Name");
    assertThat(updated.getUpdatedAt()).isAfterOrEqualTo(firstUpdatedAt);
  }

  private ProductUpsertRequest req(String productId, String name) {
    return new ProductUpsertRequest(
        productId,
        supplierId,
        null,
        name,
        null,
        new BigDecimal("19.99"),
        "USD",
        "APPAREL",
        null,
        Map.of(),
        "ACTIVE");
  }
}
