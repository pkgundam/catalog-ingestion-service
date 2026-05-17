package com.aisre.catalog.ingestion;

import com.aisre.catalog.common.errors.ErrorCode;
import com.aisre.catalog.common.storage.FileStorage;
import com.aisre.catalog.mapping.MappingRepository;
import com.aisre.catalog.mapping.MappingVersion;
import com.aisre.catalog.mapping.MappingVersionRepository;
import com.aisre.catalog.supplier.SupplierRepository;
import java.io.IOException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** Business logic for the ingestion feature. */
@Service
public class IngestionService {

  private final IngestionJobRepository jobRepository;
  private final ValidationErrorRepository errorRepository;
  private final SupplierRepository supplierRepository;
  private final MappingRepository mappingRepository;
  private final MappingVersionRepository versionRepository;
  private final FileStorage fileStorage;

  public IngestionService(
      IngestionJobRepository jobRepository,
      ValidationErrorRepository errorRepository,
      SupplierRepository supplierRepository,
      MappingRepository mappingRepository,
      MappingVersionRepository versionRepository,
      FileStorage fileStorage) {
    this.jobRepository = jobRepository;
    this.errorRepository = errorRepository;
    this.supplierRepository = supplierRepository;
    this.mappingRepository = mappingRepository;
    this.versionRepository = versionRepository;
    this.fileStorage = fileStorage;
  }

  @Transactional
  public IngestionResponse create(
      MultipartFile file, Long supplierId, Long mappingId, String correlationId, String simulate)
      throws IOException {
    if (!supplierRepository.existsById(supplierId)) {
      throw new IngestionValidationException(
          ErrorCode.SUPPLIER_NOT_FOUND, "Supplier not found: " + supplierId);
    }
    if (!mappingRepository.existsById(mappingId)) {
      throw new IngestionValidationException(
          ErrorCode.MAPPING_NOT_FOUND, "Mapping not found: " + mappingId);
    }
    MappingVersion activeVersion =
        versionRepository
            .findByMappingIdAndActiveTrue(mappingId)
            .orElseThrow(
                () ->
                    new IngestionValidationException(
                        ErrorCode.MAPPING_NOT_FOUND,
                        "No active version for mapping: " + mappingId));

    String fileKey = fileStorage.store(file.getInputStream(), file.getOriginalFilename());

    IngestionJob job = new IngestionJob();
    job.setSupplierId(supplierId);
    job.setMappingId(mappingId);
    job.setMappingVersionId(activeVersion.getId());
    job.setFileKey(fileKey);
    job.setFileName(file.getOriginalFilename() != null ? file.getOriginalFilename() : "upload");
    job.setStatus(IngestionStatus.PENDING.name());
    job.setCorrelationId(correlationId);
    job.setSimulate(simulate);
    job = jobRepository.save(job);

    return new IngestionResponse(job.getId(), job.getStatus());
  }

  @Transactional(readOnly = true)
  public IngestionJob getById(Long id) {
    return jobRepository.findById(id).orElseThrow(() -> new IngestionNotFoundException(id));
  }

  @Transactional(readOnly = true)
  public Page<ValidationError> getErrors(Long jobId, Pageable pageable) {
    if (!jobRepository.existsById(jobId)) {
      throw new IngestionNotFoundException(jobId);
    }
    return errorRepository.findByIngestionJobIdOrderByRowNumberAsc(jobId, pageable);
  }

  @Transactional
  public IngestionResponse retry(Long jobId) {
    IngestionJob original =
        jobRepository.findById(jobId).orElseThrow(() -> new IngestionNotFoundException(jobId));

    String status = original.getStatus();
    if (IngestionStatus.PENDING.name().equals(status)
        || IngestionStatus.RUNNING.name().equals(status)) {
      throw new IngestionNotRetryableException(jobId, status);
    }

    MappingVersion activeVersion =
        versionRepository
            .findByMappingIdAndActiveTrue(original.getMappingId())
            .orElseThrow(
                () ->
                    new IngestionValidationException(
                        ErrorCode.MAPPING_NOT_FOUND,
                        "No active version for mapping: " + original.getMappingId()));

    String base =
        original.getCorrelationId() != null
            ? original.getCorrelationId()
            : "job-" + original.getId();
    long retryNumber = jobRepository.countByFileKey(original.getFileKey());
    String retryCorrelationId = base + "-retry-" + retryNumber;

    IngestionJob retryJob = new IngestionJob();
    retryJob.setSupplierId(original.getSupplierId());
    retryJob.setMappingId(original.getMappingId());
    retryJob.setMappingVersionId(activeVersion.getId());
    retryJob.setFileKey(original.getFileKey());
    retryJob.setFileName(original.getFileName());
    retryJob.setStatus(IngestionStatus.PENDING.name());
    retryJob.setCorrelationId(retryCorrelationId);
    retryJob = jobRepository.save(retryJob);

    return new IngestionResponse(retryJob.getId(), retryJob.getStatus());
  }
}
