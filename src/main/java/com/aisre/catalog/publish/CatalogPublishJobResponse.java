package com.aisre.catalog.publish;

import java.time.Instant;

/** Response body for GET /catalog/publish/{id}. */
public record CatalogPublishJobResponse(
    Long id,
    String status,
    String simulate,
    int totalProducts,
    int publishedCount,
    String correlationId,
    String errorCode,
    String errorMessage,
    Instant startedAt,
    Instant completedAt,
    Instant createdAt,
    Instant updatedAt) {

  static CatalogPublishJobResponse from(CatalogPublishJob job) {
    return new CatalogPublishJobResponse(
        job.getId(),
        job.getStatus(),
        job.getSimulate(),
        job.getTotalProducts(),
        job.getPublishedCount(),
        job.getCorrelationId(),
        job.getErrorCode(),
        job.getErrorMessage(),
        job.getStartedAt(),
        job.getCompletedAt(),
        job.getCreatedAt(),
        job.getUpdatedAt());
  }
}
