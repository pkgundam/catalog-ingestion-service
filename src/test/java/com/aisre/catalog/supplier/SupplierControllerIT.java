package com.aisre.catalog.supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aisre.catalog.integration.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@AutoConfigureMockMvc
class SupplierControllerIT extends AbstractIntegrationTest {

  @Autowired private MockMvc mockMvc;
  @Autowired private SupplierRepository repository;

  @BeforeEach
  void cleanUp() {
    repository.deleteAll();
  }

  @Test
  void postSupplier_createsAndReturns201() throws Exception {
    mockMvc
        .perform(
            post("/suppliers")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"sup-it-001\",\"name\":\"IT Supplier\"}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").isNumber())
        .andExpect(jsonPath("$.code").value("sup-it-001"))
        .andExpect(jsonPath("$.name").value("IT Supplier"))
        .andExpect(jsonPath("$.active").value(true))
        .andExpect(jsonPath("$.createdAt").isNotEmpty())
        .andExpect(jsonPath("$.updatedAt").isNotEmpty());

    assertThat(repository.findAll()).hasSize(1);
  }

  @Test
  void postSupplier_duplicateCode_returns409() throws Exception {
    mockMvc
        .perform(
            post("/suppliers")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"dup-code\",\"name\":\"First\"}"))
        .andExpect(status().isCreated());

    mockMvc
        .perform(
            post("/suppliers")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"dup-code\",\"name\":\"Second\"}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.errorCode").value("DUPLICATE_SUPPLIER_CODE"))
        .andExpect(jsonPath("$.correlationId").exists());
  }

  @Test
  void postSupplier_missingCode_returns400() throws Exception {
    mockMvc
        .perform(
            post("/suppliers")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"\",\"name\":\"Name\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"))
        .andExpect(jsonPath("$.fieldErrors[0].field").value("code"));
  }

  @Test
  void postSupplier_missingName_returns400() throws Exception {
    mockMvc
        .perform(
            post("/suppliers")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"valid-code\",\"name\":\"\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"))
        .andExpect(jsonPath("$.fieldErrors[0].field").value("name"));
  }

  @Test
  void getSuppliers_returnsList() throws Exception {
    mockMvc
        .perform(
            post("/suppliers")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"s1\",\"name\":\"Supplier One\"}"))
        .andExpect(status().isCreated());
    mockMvc
        .perform(
            post("/suppliers")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"s2\",\"name\":\"Supplier Two\"}"))
        .andExpect(status().isCreated());

    mockMvc
        .perform(get("/suppliers"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(2));
  }

  @Test
  void getSuppliers_activeFilter_returnsOnlyActive() throws Exception {
    // Create one active supplier via API
    mockMvc
        .perform(
            post("/suppliers")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"s-active\",\"name\":\"Active Supplier\"}"))
        .andExpect(status().isCreated());

    // Insert an inactive supplier directly via repository
    Supplier inactive = new Supplier();
    inactive.setCode("s-inactive");
    inactive.setName("Inactive Supplier");
    inactive.setActive(false);
    repository.save(inactive);

    mockMvc
        .perform(get("/suppliers?active=true"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].code").value("s-active"));

    mockMvc
        .perform(get("/suppliers?active=false"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].code").value("s-inactive"));
  }
}
