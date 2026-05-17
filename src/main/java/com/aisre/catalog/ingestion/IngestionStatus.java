package com.aisre.catalog.ingestion;

/** Lifecycle states for an {@link IngestionJob}. */
public enum IngestionStatus {
  PENDING,
  RUNNING,
  COMPLETED,
  COMPLETED_WITH_ERRORS,
  FAILED,
  STALE
}
