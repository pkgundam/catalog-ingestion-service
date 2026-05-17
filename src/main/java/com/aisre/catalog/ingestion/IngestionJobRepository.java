package com.aisre.catalog.ingestion;

import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data JPA repository for {@link IngestionJob}. */
public interface IngestionJobRepository extends JpaRepository<IngestionJob, Long> {

  long countByFileKey(String fileKey);
}
