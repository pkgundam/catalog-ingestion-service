package com.aisre.catalog.supplier;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** REST endpoints for supplier management. */
@RestController
@RequestMapping("/suppliers")
public class SupplierController {

  private final SupplierService service;

  public SupplierController(SupplierService service) {
    this.service = service;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public SupplierResponse create(@Valid @RequestBody SupplierRequest request) {
    return SupplierResponse.from(service.create(request));
  }

  @GetMapping
  public List<SupplierResponse> list(@RequestParam(required = false) Boolean active) {
    return service.list(active).stream().map(SupplierResponse::from).toList();
  }
}
