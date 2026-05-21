package com.aisre.catalog.demo;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Domain identifiers minted by a demo scenario invocation. Each field is nullable because different
 * scenarios produce different artifacts (e.g. publish-timeout has no ingestion job; product-search
 * has no publish job). Returned inside {@link DemoTriggerResponse} so the upstream caller (Next.js
 * console, AI-SRE agent) can correlate the trigger to the rows the worker creates. {@code
 * JsonInclude.NON_NULL} keeps the wire payload tight — absent ids are omitted, not emitted as
 * {@code null}.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record WorkflowSeedIds(
    Long supplierId, Long mappingId, Long ingestionJobId, Long publishJobId) {}
