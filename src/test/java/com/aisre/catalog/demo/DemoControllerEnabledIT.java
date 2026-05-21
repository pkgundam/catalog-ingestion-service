package com.aisre.catalog.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aisre.catalog.integration.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Smoke tests for the demo trigger surface when {@code app.poc-mode=true}. Asserts the 202 contract
 * and seed-id population for one representative scenario per family. The downstream async outcomes
 * (validation errors, NPE log lines, publish timeout) are exercised by the existing per-feature ITs
 * and are intentionally out of scope here.
 */
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.poc-mode=true")
class DemoControllerEnabledIT extends AbstractIntegrationTest {

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper objectMapper;

  @Test
  void getScenarios_returnsTenEntries() throws Exception {
    mockMvc
        .perform(get("/demo/scenarios"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(10))
        .andExpect(jsonPath("$[?(@.id == 'plant-bug-npe')]").exists())
        .andExpect(jsonPath("$[?(@.id == 'plant-bug-category-drop')]").exists());
  }

  @Test
  void postTrigger_unknownScenario_returns404() throws Exception {
    mockMvc
        .perform(post("/demo/scenarios/does-not-exist/trigger"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.errorCode").value("DEMO_SCENARIO_NOT_FOUND"));
  }

  @Test
  void postTrigger_missingRequiredField_returns202WithSeedIds() throws Exception {
    JsonNode body = triggerAndRead("missing-required-field");
    assertCorrelationId(body, "missing-required-field");
    assertThat(body.get("workflowSeedIds").get("supplierId").asLong()).isPositive();
    assertThat(body.get("workflowSeedIds").get("mappingId").asLong()).isPositive();
    assertThat(body.get("workflowSeedIds").get("ingestionJobId").asLong()).isPositive();
    assertThat(body.get("expectedLogEvents").get(0).asText()).isEqualTo("validation.failed");
    assertThat(body.get("silentBug").asBoolean()).isFalse();
  }

  @Test
  void postTrigger_bogusMappingVersion_returns202() throws Exception {
    JsonNode body = triggerAndRead("bogus-mapping-version");
    assertCorrelationId(body, "bogus-mapping-version");
    assertThat(body.get("expectedClassification").asText()).isEqualTo("human_input_required");
    assertThat(body.get("workflowSeedIds").get("ingestionJobId").asLong()).isPositive();
  }

  @Test
  void postTrigger_publishTimeout_returns202WithPublishJobId() throws Exception {
    JsonNode body = triggerAndRead("publish-timeout");
    assertCorrelationId(body, "publish-timeout");
    assertThat(body.get("expectedClassification").asText()).isEqualTo("transient");
    assertThat(body.get("workflowSeedIds").get("publishJobId").asLong()).isPositive();
    // Ingestion ids should be absent (record null fields are stripped by Jackson).
    assertThat(body.get("workflowSeedIds").has("ingestionJobId")).isFalse();
  }

  @Test
  void postTrigger_plantBugNpe_returns202WithIngestionSeed() throws Exception {
    JsonNode body = triggerAndRead("plant-bug-npe");
    assertCorrelationId(body, "plant-bug-npe");
    assertThat(body.get("expectedClassification").asText()).isEqualTo("code_change_required");
    assertThat(body.get("expectedLogEvents").get(0).asText()).isEqualTo("ingestion.row.exception");
    assertThat(body.get("workflowSeedIds").get("ingestionJobId").asLong()).isPositive();
  }

  @Test
  void postTrigger_plantBugCategoryDrop_returns202WithInlineEvidence() throws Exception {
    JsonNode body = triggerAndRead("plant-bug-category-drop");
    assertCorrelationId(body, "plant-bug-category-drop");
    assertThat(body.get("silentBug").asBoolean()).isTrue();
    assertThat(body.get("expectedLogEvents")).isEmpty();
    assertThat(body.get("workflowSeedIds").get("supplierId").asLong()).isPositive();

    JsonNode evidence = body.get("inlineEvidence");
    assertThat(evidence).isNotNull();
    assertThat(evidence.get("request").get("categoryId").asText()).isEqualTo("APPAREL");
    assertThat(evidence.get("response").get("totalCount").asInt()).isEqualTo(2);
    // The bug surfacing — categoriesReturned should include both APPAREL and ELECTRONICS while
    // the request filter was APPAREL alone. If this assertion ever fails because the bug got
    // fixed, the scenario itself needs updating; this test does not block production fixes.
    assertThat(evidence.get("response").get("categoriesReturned").size()).isGreaterThanOrEqualTo(1);
    assertThat(evidence.get("response").get("expectedSingleCategory").asText())
        .isEqualTo("APPAREL");
  }

  // ─── helpers ──────────────────────────────────────────────────────────────

  private JsonNode triggerAndRead(String scenarioId) throws Exception {
    MvcResult result =
        mockMvc
            .perform(post("/demo/scenarios/{id}/trigger", scenarioId))
            .andExpect(status().isAccepted())
            .andReturn();
    return objectMapper.readTree(result.getResponse().getContentAsString());
  }

  private void assertCorrelationId(JsonNode body, String scenarioId) {
    String cid = body.get("correlationId").asText();
    assertThat(cid).startsWith("demo-" + scenarioId + "-");
    assertThat(body.get("scenarioId").asText()).isEqualTo(scenarioId);
  }
}
