package com.aisre.catalog.ingestion;

/** Response for {@code POST /ingestions}. */
public record IngestionResponse(Long id, String status) {}
