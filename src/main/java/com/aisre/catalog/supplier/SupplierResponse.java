package com.aisre.catalog.supplier;

import java.time.Instant;

/** Response body for supplier endpoints. */
public record SupplierResponse(
    Long id, String code, String name, boolean active, Instant createdAt, Instant updatedAt) {

  static SupplierResponse from(Supplier supplier) {
    return new SupplierResponse(
        supplier.getId(),
        supplier.getCode(),
        supplier.getName(),
        supplier.isActive(),
        supplier.getCreatedAt(),
        supplier.getUpdatedAt());
  }
}
