package com.aisre.catalog.demo;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Body of a {@code POST /demo/scenarios/{id}/trigger} 202 response. {@code workflowSeedIds}, {@code
 * expectedLogEvents}, and {@code inlineEvidence} are populated as the scenario shape demands; null
 * fields are omitted from the serialised JSON.
 *
 * <p>{@code correlationId} is the cheapest narrowing key the AI-SRE Logger Agent can use against
 * Log Analytics; every log line emitted by the worker thread spawned by this trigger carries it
 * (propagated via {@code MdcTaskDecorator}).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record DemoTriggerResponse(
    String scenarioId,
    String correlationId,
    WorkflowSeedIds workflowSeedIds,
    List<String> expectedLogEvents,
    String expectedClassification,
    boolean silentBug,
    Instant triggeredAt,
    Map<String, Object> inlineEvidence) {}
