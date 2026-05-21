package com.aisre.catalog.demo;

import com.aisre.catalog.common.logging.LogFields;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI-SRE demo trigger surface. Lets the Next.js demo console (and {@code trigger-failures.sh}) fire
 * incident scenarios on demand for the AI-SRE agent to diagnose. Whole controller is gated behind
 * {@code app.poc-mode=true}; production deployments never load the bean and {@code GET
 * /demo/scenarios} returns 404 — matches the existing simulate-flag convention.
 *
 * <p>Each trigger mints a descriptive correlation id (e.g. {@code demo-plant-bug-npe-a4f12345}),
 * pushes it into MDC for the request, and returns it in the response body. {@code MdcTaskDecorator}
 * propagates the id into any {@code @Async} worker threads spawned by the scenario so every log
 * line emitted by the scenario carries it — the AI-SRE Logger Agent can run a single
 * correlation-id-mode KQL and see the whole story.
 */
@RestController
@RequestMapping("/demo/scenarios")
@ConditionalOnProperty(name = "app.poc-mode", havingValue = "true")
public class DemoController {

  private final DemoScenarioRegistry registry;
  private final DemoScenarioExecutor executor;

  public DemoController(DemoScenarioRegistry registry, DemoScenarioExecutor executor) {
    this.registry = registry;
    this.executor = executor;
  }

  @GetMapping
  public List<DemoScenario> list() {
    return registry.all();
  }

  @PostMapping("/{id}/trigger")
  @ResponseStatus(HttpStatus.ACCEPTED)
  public DemoTriggerResponse trigger(@PathVariable String id) throws IOException {
    String correlationId = "demo-" + id + "-" + UUID.randomUUID().toString().substring(0, 8);
    String previous = MDC.get(LogFields.CORRELATION_ID);
    MDC.put(LogFields.CORRELATION_ID, correlationId);
    try {
      return executor.trigger(id, correlationId);
    } finally {
      if (previous == null) {
        MDC.remove(LogFields.CORRELATION_ID);
      } else {
        MDC.put(LogFields.CORRELATION_ID, previous);
      }
    }
  }
}
