package com.aisre.catalog.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aisre.catalog.integration.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Confirms the demo controller bean is NOT loaded when {@code app.poc-mode} is unset / false, and
 * the {@code /demo/scenarios} endpoints return 404. This is the production-safety guarantee — no
 * environment without explicit POC opt-in can hit a scenario trigger.
 */
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.poc-mode=false")
class DemoControllerDisabledIT extends AbstractIntegrationTest {

  @Autowired private MockMvc mockMvc;
  @Autowired private ApplicationContext applicationContext;

  @Test
  void getScenarios_pocModeOff_returns404() throws Exception {
    mockMvc.perform(get("/demo/scenarios")).andExpect(status().isNotFound());
  }

  @Test
  void postTrigger_pocModeOff_returns404() throws Exception {
    mockMvc.perform(post("/demo/scenarios/plant-bug-npe/trigger")).andExpect(status().isNotFound());
  }

  @Test
  void demoBeans_pocModeOff_areNotLoaded() {
    assertThat(applicationContext.containsBean("demoController")).isFalse();
    assertThat(applicationContext.containsBean("demoScenarioRegistry")).isFalse();
    assertThat(applicationContext.containsBean("demoScenarioExecutor")).isFalse();
  }
}
