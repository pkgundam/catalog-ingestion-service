package com.aisre.catalog.ingestion;

import java.time.Instant;

/** Response body for {@code GET /ingestions/{id}}. */
public record IngestionJobResponse(
    Long id,
    String status,
    Long supplierId,
    Long mappingId,
    Long mappingVersionId,
    String fileName,
    int totalRows,
    int successCount,
    int errorCount,
    String correlationId,
    Instant startedAt,
    Instant completedAt,
    Instant createdAt,
    Instant updatedAt) {

  static IngestionJobResponse from(IngestionJob job) {
    return new IngestionJobResponse(
        job.getId(),
        job.getStatus(),
        job.getSupplierId(),
        job.getMappingId(),
        job.getMappingVersionId(),
        job.getFileName(),
        job.getTotalRows(),
        job.getSuccessCount(),
        job.getErrorCount(),
        job.getCorrelationId(),
        job.getStartedAt(),
        job.getCompletedAt(),
        job.getCreatedAt(),
        job.getUpdatedAt());
  }
}
