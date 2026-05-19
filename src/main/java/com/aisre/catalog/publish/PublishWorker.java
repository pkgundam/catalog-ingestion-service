package com.aisre.catalog.publish;

import com.aisre.catalog.common.errors.ErrorCode;
import com.aisre.catalog.common.logging.LogFields;
import com.aisre.catalog.common.logging.StructuredLogger;
import com.aisre.catalog.product.Product;
import com.aisre.catalog.product.ProductRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * Async publish worker. Walks all active products with a configurable per-product delay. The {@code
 * simulate=timeout} flag injects a {@link PublishTimeoutException} at ~50% progress, modelling the
 * eighth controlled failure scenario (T-014).
 */
@Component
public class PublishWorker {

  private static final StructuredLogger log = StructuredLogger.forClass(PublishWorker.class);

  private final CatalogPublishJobRepository jobRepository;
  private final ProductRepository productRepository;

  @Value("${publish.simulate.per-product-delay-ms:25}")
  private long perProductDelayMs;

  public PublishWorker(
      CatalogPublishJobRepository jobRepository, ProductRepository productRepository) {
    this.jobRepository = jobRepository;
    this.productRepository = productRepository;
  }

  @Async
  public void run(Long jobId) {
    CatalogPublishJob job = jobRepository.findById(jobId).orElse(null);
    if (job == null) return;

    // Snapshot the prior MDC so we can restore it cleanly on the async thread.
    String prevCorrelationId = MDC.get(LogFields.CORRELATION_ID);
    String prevPublishJobId = MDC.get(LogFields.PUBLISH_JOB_ID);
    if (job.getCorrelationId() != null) {
      MDC.put(LogFields.CORRELATION_ID, job.getCorrelationId());
    }
    MDC.put(LogFields.PUBLISH_JOB_ID, String.valueOf(job.getId()));

    try {
      runInner(job);
    } finally {
      if (prevCorrelationId == null) {
        MDC.remove(LogFields.CORRELATION_ID);
      } else {
        MDC.put(LogFields.CORRELATION_ID, prevCorrelationId);
      }
      if (prevPublishJobId == null) {
        MDC.remove(LogFields.PUBLISH_JOB_ID);
      } else {
        MDC.put(LogFields.PUBLISH_JOB_ID, prevPublishJobId);
      }
    }
  }

  private void runInner(CatalogPublishJob job) {
    job.setStatus(CatalogPublishStatus.RUNNING.name());
    job.setStartedAt(Instant.now());
    job = jobRepository.save(job);

    log.info("publish.started", Map.of(LogFields.PUBLISH_JOB_ID, String.valueOf(job.getId())));

    try {
      List<Product> products = productRepository.findByStatus("ACTIVE");
      int total = products.size();
      int timeoutAt = total / 2;
      job.setTotalProducts(total);
      job = jobRepository.save(job);

      int published = 0;
      for (Product ignored : products) {
        if ("timeout".equals(job.getSimulate()) && total > 0 && published >= timeoutAt) {
          throw new PublishTimeoutException(job.getId());
        }
        if (perProductDelayMs > 0) {
          Thread.sleep(perProductDelayMs);
        }
        published++;
      }

      job.setPublishedCount(published);
      job.setStatus(CatalogPublishStatus.COMPLETED.name());
      job.setCompletedAt(Instant.now());
      jobRepository.save(job);

      log.info(
          "publish.completed",
          Map.of(
              LogFields.PUBLISH_JOB_ID,
              String.valueOf(job.getId()),
              "publishedCount",
              String.valueOf(published)));

    } catch (PublishTimeoutException e) {
      job.setStatus(CatalogPublishStatus.FAILED.name());
      job.setErrorCode(ErrorCode.PUBLISH_TIMEOUT.name());
      job.setErrorMessage(e.getMessage());
      job.setCompletedAt(Instant.now());
      jobRepository.save(job);

      log.error(
          "publish.failed",
          e,
          Map.of(
              LogFields.PUBLISH_JOB_ID,
              String.valueOf(job.getId()),
              LogFields.ERROR_CODE,
              ErrorCode.PUBLISH_TIMEOUT.name()));

    } catch (Exception e) {
      job.setStatus(CatalogPublishStatus.FAILED.name());
      job.setErrorCode(ErrorCode.INTERNAL_ERROR.name());
      job.setErrorMessage(e.getMessage());
      job.setCompletedAt(Instant.now());
      jobRepository.save(job);

      log.error(
          "publish.failed",
          e,
          Map.of(
              LogFields.PUBLISH_JOB_ID,
              String.valueOf(job.getId()),
              LogFields.ERROR_CODE,
              ErrorCode.INTERNAL_ERROR.name()));
    }
  }
}
