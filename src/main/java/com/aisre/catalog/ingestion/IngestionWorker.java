package com.aisre.catalog.ingestion;

import com.aisre.catalog.common.errors.ErrorCode;
import com.aisre.catalog.common.logging.LogFields;
import com.aisre.catalog.common.logging.StructuredLogger;
import com.aisre.catalog.common.storage.FileStorage;
import com.aisre.catalog.mapping.MappingEngine;
import com.aisre.catalog.mapping.MappingResult;
import com.aisre.catalog.mapping.MappingSpec;
import com.aisre.catalog.mapping.MappingVersion;
import com.aisre.catalog.mapping.MappingVersionRepository;
import com.aisre.catalog.product.ProductUpsertDao;
import com.aisre.catalog.product.ProductUpsertRequest;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.slf4j.MDC;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * Async ingestion worker. Reads the stored CSV, applies the mapping engine to each row, upserts
 * valid products, records per-row validation errors, and updates the job status. Supports the
 * {@code simulate} field for controlled-failure testing (T-012).
 */
@Component
public class IngestionWorker {

  private static final StructuredLogger log = StructuredLogger.forClass(IngestionWorker.class);

  private final IngestionJobRepository jobRepository;
  private final ValidationErrorRepository errorRepository;
  private final MappingVersionRepository versionRepository;
  private final MappingEngine engine;
  private final FileStorage fileStorage;
  private final ProductUpsertDao upsertDao;

  public IngestionWorker(
      IngestionJobRepository jobRepository,
      ValidationErrorRepository errorRepository,
      MappingVersionRepository versionRepository,
      MappingEngine engine,
      FileStorage fileStorage,
      ProductUpsertDao upsertDao) {
    this.jobRepository = jobRepository;
    this.errorRepository = errorRepository;
    this.versionRepository = versionRepository;
    this.engine = engine;
    this.fileStorage = fileStorage;
    this.upsertDao = upsertDao;
  }

  @Async
  public void run(Long jobId) {
    IngestionJob job = jobRepository.findById(jobId).orElse(null);
    if (job == null) return;

    // Populate MDC with the full job context so every downstream log line emitted by
    // this async worker (including row-level validation errors and exceptions) carries
    // enough information for an AI-SRE agent to reason about scope and impact.
    Map<String, String> mdcSnapshot = pushJobContextToMdc(job);

    try {
      processJob(job);
    } finally {
      restoreMdc(mdcSnapshot);
    }
  }

  private void processJob(IngestionJob job) {
    job.setStatus(IngestionStatus.RUNNING.name());
    job.setStartedAt(Instant.now());
    jobRepository.save(job);

    String simulate = job.getSimulate();
    if ("bogusMappingVersion".equals(simulate)) {
      failJob(job, ErrorCode.BAD_MAPPING_VERSION.name(), "Simulated bogus mapping version", null);
      return;
    }
    if ("unsupportedFormat".equals(simulate)) {
      failJob(job, ErrorCode.UNSUPPORTED_FORMAT.name(), "Simulated unsupported file format", null);
      return;
    }

    MappingVersion version = versionRepository.findById(job.getMappingVersionId()).orElse(null);
    if (version == null) {
      failJob(
          job,
          ErrorCode.BAD_MAPPING_VERSION.name(),
          "Mapping version not found: " + job.getMappingVersionId(),
          null);
      return;
    }

    List<ValidationError> rowErrors = new ArrayList<>();
    int totalRows = 0;
    int successCount = 0;
    Set<String> seenProductIds = new HashSet<>();

    try (InputStream is = fileStorage.read(job.getFileKey());
        CSVParser parser =
            CSVFormat.DEFAULT
                .builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .build()
                .parse(new InputStreamReader(is, StandardCharsets.UTF_8))) {

      for (CSVRecord record : parser) {
        totalRows++;
        int rowNumber = (int) record.getRecordNumber();
        Map<String, String> row = record.toMap();

        MappingResult result;
        try {
          result = engine.apply(version.getSpec(), row);
        } catch (RuntimeException ex) {
          // Defensive: an unhandled exception from the engine (e.g. NPE in a transform)
          // would otherwise propagate out of the async task without a structured log
          // line. Capture it here, record a row-level error, and keep processing the
          // rest of the file so a single bad row doesn't take down the whole job.
          logRowException(job, rowNumber, ex);
          rowErrors.add(buildExceptionError(job.getId(), rowNumber, ex, row));
          continue;
        }
        List<MappingResult.MappingError> perRowErrors = new ArrayList<>(result.errors());

        if (perRowErrors.isEmpty() && hasImageRule(version.getSpec())) {
          String primaryImage = getNestedString(result.product(), "media", "primaryImage");
          if (primaryImage == null) {
            perRowErrors.add(
                new MappingResult.MappingError(
                    ErrorCode.NULL_IMAGE.name(),
                    "media.primaryImage",
                    "Product primary image is missing"));
          }
        }

        if (perRowErrors.isEmpty()) {
          String productId = (String) result.product().get("productId");
          if (productId != null && !seenProductIds.add(productId)) {
            perRowErrors.add(
                new MappingResult.MappingError(
                    ErrorCode.DUPLICATE_SKU.name(),
                    "productId",
                    "Duplicate product ID within file: " + productId));
          }
        }

        if (!perRowErrors.isEmpty()) {
          for (MappingResult.MappingError me : perRowErrors) {
            rowErrors.add(buildError(job.getId(), rowNumber, me, row));
            logRowError(job, rowNumber, me);
          }
        } else {
          upsertDao.upsert(toUpsertRequest(result.product(), job));
          successCount++;
        }
      }

    } catch (IOException e) {
      failJob(job, ErrorCode.INTERNAL_ERROR.name(), "I/O error reading file: " + e.getMessage(), e);
      return;
    }

    if (!rowErrors.isEmpty()) {
      errorRepository.saveAll(rowErrors);
    }

    String finalStatus =
        rowErrors.isEmpty()
            ? IngestionStatus.COMPLETED.name()
            : IngestionStatus.COMPLETED_WITH_ERRORS.name();
    job.setStatus(finalStatus);
    job.setTotalRows(totalRows);
    job.setSuccessCount(successCount);
    job.setErrorCount(rowErrors.size());
    job.setCompletedAt(Instant.now());
    jobRepository.save(job);

    log.info(
        "ingestion.completed",
        Map.of(
            LogFields.INGESTION_ID,
            String.valueOf(job.getId()),
            LogFields.SUPPLIER_ID,
            String.valueOf(job.getSupplierId()),
            LogFields.MAPPING_ID,
            String.valueOf(job.getMappingId()),
            LogFields.MAPPING_VERSION,
            String.valueOf(job.getMappingVersionId()),
            LogFields.FILE_NAME,
            job.getFileName(),
            "totalRows",
            String.valueOf(totalRows),
            "successCount",
            String.valueOf(successCount),
            "errorCount",
            String.valueOf(rowErrors.size())));
  }

  /**
   * Emit one structured ERROR log line per row-level validation failure so an AI-SRE agent watching
   * Log Analytics sees every {@code errorCode} (not just the simulate-flag failures that already
   * log via {@link #failJob}).
   */
  private void logRowError(IngestionJob job, int rowNumber, MappingResult.MappingError me) {
    Map<String, String> fields = new HashMap<>();
    fields.put(LogFields.INGESTION_ID, String.valueOf(job.getId()));
    fields.put(LogFields.SUPPLIER_ID, String.valueOf(job.getSupplierId()));
    fields.put(LogFields.MAPPING_ID, String.valueOf(job.getMappingId()));
    fields.put(LogFields.MAPPING_VERSION, String.valueOf(job.getMappingVersionId()));
    fields.put(LogFields.FILE_NAME, job.getFileName());
    fields.put(LogFields.ERROR_CODE, me.errorCode());
    fields.put(LogFields.FIELD_PATH, me.fieldPath() == null ? "" : me.fieldPath());
    fields.put("rowNumber", String.valueOf(rowNumber));
    fields.put("reason", me.message());
    log.info("validation.failed", fields);
  }

  /**
   * Emit a structured ERROR log line (with stack trace) for an unhandled runtime exception thrown
   * from the mapping engine. Without this, the exception would propagate out of the async task and
   * the only artifact would be an unstructured Spring async-uncaught log.
   */
  private void logRowException(IngestionJob job, int rowNumber, RuntimeException ex) {
    Map<String, String> fields = new HashMap<>();
    fields.put(LogFields.INGESTION_ID, String.valueOf(job.getId()));
    fields.put(LogFields.SUPPLIER_ID, String.valueOf(job.getSupplierId()));
    fields.put(LogFields.MAPPING_ID, String.valueOf(job.getMappingId()));
    fields.put(LogFields.MAPPING_VERSION, String.valueOf(job.getMappingVersionId()));
    fields.put(LogFields.FILE_NAME, job.getFileName());
    fields.put(LogFields.ERROR_CODE, ErrorCode.INTERNAL_ERROR.name());
    fields.put("rowNumber", String.valueOf(rowNumber));
    fields.put("reason", ex.getMessage() == null ? ex.getClass().getName() : ex.getMessage());
    log.error("ingestion.row.exception", ex, fields);
  }

  private ValidationError buildExceptionError(
      Long jobId, int rowNumber, RuntimeException ex, Map<String, String> row) {
    ValidationError ve = new ValidationError();
    ve.setIngestionJobId(jobId);
    ve.setRowNumber(rowNumber);
    ve.setErrorCode(ErrorCode.INTERNAL_ERROR.name());
    ve.setFieldPath("");
    ve.setMessage(
        ex.getClass().getSimpleName() + ": " + (ex.getMessage() == null ? "" : ex.getMessage()));
    ve.setRawRow(row);
    return ve;
  }

  private Map<String, String> pushJobContextToMdc(IngestionJob job) {
    Map<String, String> previous = new HashMap<>();
    putAndSnapshot(previous, LogFields.CORRELATION_ID, job.getCorrelationId());
    putAndSnapshot(previous, LogFields.INGESTION_ID, String.valueOf(job.getId()));
    putAndSnapshot(previous, LogFields.SUPPLIER_ID, String.valueOf(job.getSupplierId()));
    putAndSnapshot(previous, LogFields.MAPPING_ID, String.valueOf(job.getMappingId()));
    putAndSnapshot(previous, LogFields.MAPPING_VERSION, String.valueOf(job.getMappingVersionId()));
    putAndSnapshot(previous, LogFields.FILE_NAME, job.getFileName());
    return previous;
  }

  private static void putAndSnapshot(Map<String, String> snapshot, String key, String value) {
    snapshot.put(key, MDC.get(key));
    if (value != null) {
      MDC.put(key, value);
    }
  }

  private static void restoreMdc(Map<String, String> snapshot) {
    snapshot.forEach(
        (key, value) -> {
          if (value == null) {
            MDC.remove(key);
          } else {
            MDC.put(key, value);
          }
        });
  }

  private void failJob(IngestionJob job, String errorCode, String reason, Throwable cause) {
    job.setStatus(IngestionStatus.FAILED.name());
    job.setCompletedAt(Instant.now());
    jobRepository.save(job);
    Map<String, String> fields =
        Map.of(
            LogFields.INGESTION_ID,
            String.valueOf(job.getId()),
            LogFields.FILE_NAME,
            job.getFileName(),
            LogFields.ERROR_CODE,
            errorCode,
            "reason",
            reason);
    if (cause != null) {
      log.error("ingestion.failed", cause, fields);
    } else {
      log.info("ingestion.failed", fields);
    }
  }

  private ValidationError buildError(
      Long jobId, int rowNumber, MappingResult.MappingError me, Map<String, String> row) {
    ValidationError ve = new ValidationError();
    ve.setIngestionJobId(jobId);
    ve.setRowNumber(rowNumber);
    ve.setErrorCode(me.errorCode());
    ve.setFieldPath(me.fieldPath());
    ve.setMessage(me.message());
    ve.setRawRow(row);
    return ve;
  }

  private static boolean hasImageRule(MappingSpec spec) {
    return spec.rules().stream().anyMatch(r -> "media.primaryImage".equals(r.target()));
  }

  private ProductUpsertRequest toUpsertRequest(Map<String, Object> product, IngestionJob job) {
    String productId = (String) product.get("productId");
    String name = (String) product.get("name");
    String description = (String) product.get("description");
    String currency = (String) product.getOrDefault("currency", "USD");
    String categoryId = (String) product.get("categoryId");
    String primaryImage = getNestedString(product, "media", "primaryImage");
    BigDecimal price = parseBigDecimal((String) product.get("price"));
    return new ProductUpsertRequest(
        productId,
        job.getSupplierId(),
        job.getMappingVersionId(),
        name,
        description,
        price,
        currency,
        categoryId,
        primaryImage,
        Map.of(),
        "ACTIVE");
  }

  @SuppressWarnings("unchecked")
  private static String getNestedString(Map<String, Object> map, String... keys) {
    Map<String, Object> current = map;
    for (int i = 0; i < keys.length - 1; i++) {
      Object v = current.get(keys[i]);
      if (!(v instanceof Map)) return null;
      current = (Map<String, Object>) v;
    }
    return (String) current.get(keys[keys.length - 1]);
  }

  private static BigDecimal parseBigDecimal(String s) {
    if (s == null || s.isBlank()) return null;
    try {
      return new BigDecimal(s);
    } catch (NumberFormatException e) {
      return null;
    }
  }
}
