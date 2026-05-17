package com.aisre.catalog.ingestion;

import com.aisre.catalog.common.logging.LogFields;
import com.aisre.catalog.common.logging.StructuredLogger;
import java.util.Map;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * Async ingestion worker. T-011a: stub that logs receipt only. T-011b will replace this with real
 * CSV parsing, mapping-engine application, and product upsert.
 */
@Component
public class IngestionWorker {

  private static final StructuredLogger log = StructuredLogger.forClass(IngestionWorker.class);

  private final IngestionJobRepository jobRepository;

  public IngestionWorker(IngestionJobRepository jobRepository) {
    this.jobRepository = jobRepository;
  }

  @Async
  public void run(Long jobId) {
    IngestionJob job = jobRepository.findById(jobId).orElse(null);
    if (job == null) return;

    log.info(
        "ingestion.received",
        Map.of(
            LogFields.INGESTION_ID, String.valueOf(job.getId()),
            LogFields.SUPPLIER_ID, String.valueOf(job.getSupplierId()),
            LogFields.MAPPING_ID, String.valueOf(job.getMappingId()),
            LogFields.MAPPING_VERSION, String.valueOf(job.getMappingVersionId()),
            LogFields.FILE_NAME, job.getFileName()));
  }
}
