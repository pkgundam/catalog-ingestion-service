package com.aisre.catalog.ingestion;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data JPA repository for {@link ValidationError}. */
public interface ValidationErrorRepository extends JpaRepository<ValidationError, Long> {

  Page<ValidationError> findByIngestionJobIdOrderByRowNumberAsc(
      Long ingestionJobId, Pageable pageable);
}
