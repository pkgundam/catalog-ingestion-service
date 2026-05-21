package com.aisre.catalog.demo;

import java.util.List;

/**
 * Metadata for one AI-SRE training scenario the demo controller can trigger on demand. Returned by
 * {@code GET /demo/scenarios}. The {@code id} is also the URL slug used in {@code POST
 * /demo/scenarios/{id}/trigger}.
 *
 * <p>This is POC-only metadata (per PRD-04 demo narrative); the Next.js console and {@code
 * trigger-failures.sh} consume it to drive the AI-SRE agent through known-good incident shapes.
 */
public record DemoScenario(
    String id,
    String name,
    String description,
    List<String> expectedLogEvents,
    String expectedClassification,
    boolean silentBug,
    int durationEstimateSec) {}
