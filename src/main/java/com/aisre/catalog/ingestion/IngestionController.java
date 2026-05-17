package com.aisre.catalog.ingestion;

import com.aisre.catalog.common.logging.LogFields;
import java.io.IOException;
import org.slf4j.MDC;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** REST endpoints for ingestion job submission and monitoring. */
@RestController
@RequestMapping("/ingestions")
public class IngestionController {

  private final IngestionService service;
  private final IngestionWorker worker;

  public IngestionController(IngestionService service, IngestionWorker worker) {
    this.service = service;
    this.worker = worker;
  }

  @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.ACCEPTED)
  public IngestionResponse create(
      @RequestParam("file") MultipartFile file,
      @RequestParam("supplierId") Long supplierId,
      @RequestParam("mappingId") Long mappingId,
      @RequestParam(value = "simulate", required = false) String simulate)
      throws IOException {
    String correlationId = MDC.get(LogFields.CORRELATION_ID);
    IngestionResponse response =
        service.create(file, supplierId, mappingId, correlationId, simulate);
    worker.run(response.id());
    return response;
  }

  @GetMapping("/{id}")
  public IngestionJobResponse getStatus(@PathVariable Long id) {
    return IngestionJobResponse.from(service.getById(id));
  }

  @GetMapping("/{id}/errors")
  public Page<ValidationErrorResponse> getErrors(
      @PathVariable Long id, @PageableDefault(size = 20) Pageable pageable) {
    return service.getErrors(id, pageable).map(ValidationErrorResponse::from);
  }

  @PostMapping("/{id}/retry")
  @ResponseStatus(HttpStatus.ACCEPTED)
  public IngestionResponse retry(@PathVariable Long id) {
    IngestionResponse response = service.retry(id);
    worker.run(response.id());
    return response;
  }
}
