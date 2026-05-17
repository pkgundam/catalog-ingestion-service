package com.aisre.catalog.product;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

/** Response shape for product endpoints. */
public record ProductResponse(
    String productId,
    Long supplierId,
    Long sourceMappingVersionId,
    String name,
    String description,
    BigDecimal price,
    String currency,
    String categoryId,
    String primaryImage,
    Map<String, Object> attributes,
    String status,
    Instant createdAt,
    Instant updatedAt) {

  static ProductResponse from(Product p) {
    return new ProductResponse(
        p.getProductId(),
        p.getSupplierId(),
        p.getSourceMappingVersionId(),
        p.getName(),
        p.getDescription(),
        p.getPrice(),
        p.getCurrency(),
        p.getCategoryId(),
        p.getPrimaryImage(),
        p.getAttributes(),
        p.getStatus(),
        p.getCreatedAt(),
        p.getUpdatedAt());
  }
}
