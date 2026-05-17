package com.aisre.catalog.incident;

import static org.assertj.core.api.Assertions.assertThat;

import com.aisre.catalog.integration.AbstractIntegrationTest;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class IncidentRecordIT extends AbstractIntegrationTest {

  @Autowired private IncidentRecordRepository repository;

  @Test
  void roundTrip_persistsAndReadsBack() {
    IncidentRecord record = new IncidentRecord();
    record.setServiceId("catalog-ingestion-service");
    record.setCorrelationId("corr-001");
    record.setErrorCode("PUBLISH_TIMEOUT");
    record.setSeverity("HIGH");
    record.setTitle("Publish job timed out");
    record.setDescription("Simulated timeout during catalog publish");
    record.setSourceEvent(Map.of("jobId", "42", "simulate", "timeout"));

    IncidentRecord saved = repository.save(record);
    assertThat(saved.getId()).isNotNull();

    IncidentRecord loaded = repository.findById(saved.getId()).orElseThrow();
    assertThat(loaded.getServiceId()).isEqualTo("catalog-ingestion-service");
    assertThat(loaded.getErrorCode()).isEqualTo("PUBLISH_TIMEOUT");
    assertThat(loaded.getSeverity()).isEqualTo("HIGH");
    assertThat(loaded.getSourceEvent()).containsEntry("jobId", "42");
    assertThat(loaded.getCreatedAt()).isNotNull();
    assertThat(loaded.getUpdatedAt()).isNotNull();
    assertThat(loaded.getResolvedAt()).isNull();

    repository.delete(saved);
  }
}
