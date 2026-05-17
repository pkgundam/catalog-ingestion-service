package com.aisre.catalog.incident;

import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data JPA repository for {@link IncidentRecord}. */
public interface IncidentRecordRepository extends JpaRepository<IncidentRecord, Long> {}
