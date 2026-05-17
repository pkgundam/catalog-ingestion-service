package com.aisre.catalog.publish;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CatalogPublishService {

  private final CatalogPublishJobRepository jobRepository;

  public CatalogPublishService(CatalogPublishJobRepository jobRepository) {
    this.jobRepository = jobRepository;
  }

  @Transactional
  public CatalogPublishResponse create(String simulate, String correlationId) {
    CatalogPublishJob job = new CatalogPublishJob();
    job.setStatus(CatalogPublishStatus.PENDING.name());
    job.setSimulate(simulate);
    job.setCorrelationId(correlationId);
    job = jobRepository.save(job);
    return new CatalogPublishResponse(job.getId(), job.getStatus());
  }

  @Transactional(readOnly = true)
  public CatalogPublishJob getById(Long id) {
    return jobRepository.findById(id).orElseThrow(() -> new CatalogPublishNotFoundException(id));
  }
}
