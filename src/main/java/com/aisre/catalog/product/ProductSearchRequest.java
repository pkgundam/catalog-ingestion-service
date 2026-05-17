package com.aisre.catalog.product;

/** Request body for {@code POST /products/search}. pageSize is capped at 100. */
public record ProductSearchRequest(
    String query, Long supplierId, String categoryId, int page, int pageSize) {

  public ProductSearchRequest {
    if (page < 0) page = 0;
    if (pageSize < 1) pageSize = 1;
    if (pageSize > 100) pageSize = 100;
  }
}
