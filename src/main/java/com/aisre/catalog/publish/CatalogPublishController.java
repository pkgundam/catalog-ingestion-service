package com.aisre.catalog.publish;

import com.aisre.catalog.common.logging.LogFields;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** REST endpoints for catalog publish jobs. */
@RestController
@RequestMapping("/catalog/publish")
public class CatalogPublishController {

  private final CatalogPublishService service;
  private final PublishWorker worker;

  public CatalogPublishController(CatalogPublishService service, PublishWorker worker) {
    this.service = service;
    this.worker = worker;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.ACCEPTED)
  public CatalogPublishResponse create(
      @RequestParam(value = "simulate", required = false) String simulate) {
    String correlationId = MDC.get(LogFields.CORRELATION_ID);
    CatalogPublishResponse response = service.create(simulate, correlationId);
    worker.run(response.id());
    return response;
  }

  @GetMapping("/{id}")
  public CatalogPublishJobResponse getStatus(@PathVariable Long id) {
    return CatalogPublishJobResponse.from(service.getById(id));
  }
}
