package com.aisre.catalog.ingestion;

import com.aisre.catalog.common.errors.ErrorCode;
import com.aisre.catalog.common.storage.FileStorage;
import com.aisre.catalog.mapping.MappingRepository;
import com.aisre.catalog.mapping.MappingVersion;
import com.aisre.catalog.mapping.MappingVersionRepository;
import com.aisre.catalog.supplier.SupplierRepository;
import java.io.IOException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** Business logic for the ingestion feature. */
@Service
public class IngestionService {

  private final IngestionJobRepository jobRepository;
  private final SupplierRepository supplierRepository;
  private final MappingRepository mappingRepository;
  private final MappingVersionRepository versionRepository;
  private final FileStorage fileStorage;

  public IngestionService(
      IngestionJobRepository jobRepository,
      SupplierRepository supplierRepository,
      MappingRepository mappingRepository,
      MappingVersionRepository versionRepository,
      FileStorage fileStorage) {
    this.jobRepository = jobRepository;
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
}
