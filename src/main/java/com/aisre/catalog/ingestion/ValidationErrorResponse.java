package com.aisre.catalog.ingestion;

import java.time.Instant;
import java.util.Map;

/** Response body for items in {@code GET /ingestions/{id}/errors}. */
public record ValidationErrorResponse(
    Long id,
    Long ingestionJobId,
    int rowNumber,
    String errorCode,
    String fieldPath,
    String message,
    Map<String, String> rawRow,
    Instant createdAt) {

  static ValidationErrorResponse from(ValidationError e) {
    return new ValidationErrorResponse(
        e.getId(),
        e.getIngestionJobId(),
        e.getRowNumber(),
        e.getErrorCode(),
        e.getFieldPath(),
        e.getMessage(),
        e.getRawRow(),
        e.getCreatedAt());
  }
}
