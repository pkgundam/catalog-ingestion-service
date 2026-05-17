package com.aisre.catalog.mapping;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** REST endpoints for mapping management. */
@RestController
@RequestMapping("/mappings")
public class MappingController {

  private final MappingService service;

  public MappingController(MappingService service) {
    this.service = service;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public MappingResponse create(@Valid @RequestBody MappingRequest request) {
    return service.create(request);
  }

  @GetMapping
  public List<MappingResponse> list(@RequestParam(required = false) Long supplierId) {
    return service.list(supplierId);
  }

  @GetMapping("/{id}")
  public MappingResponse getById(@PathVariable Long id) {
    return service.getById(id);
  }

  @PutMapping("/{id}")
  public MappingResponse addVersion(
      @PathVariable Long id, @Valid @RequestBody MappingVersionRequest request) {
    return service.addVersion(id, request);
  }

  @PostMapping("/{id}/preview")
  public MappingResult preview(@PathVariable Long id, @Valid @RequestBody PreviewRequest request) {
    return service.preview(id, request);
  }
}
