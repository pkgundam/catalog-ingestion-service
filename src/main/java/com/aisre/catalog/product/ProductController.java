package com.aisre.catalog.product;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** REST endpoints for product search and retrieval. */
@RestController
@RequestMapping("/products")
public class ProductController {

  private final ProductService service;

  public ProductController(ProductService service) {
    this.service = service;
  }

  @PostMapping("/search")
  public ProductSearchResponse search(@RequestBody ProductSearchRequest request) {
    return service.search(request);
  }

  @GetMapping("/{productId}")
  public ProductResponse getById(@PathVariable String productId) {
    return service.getById(productId);
  }
}
