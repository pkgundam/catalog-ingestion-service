package com.aisre.catalog.mapping;

import java.time.Instant;
import java.util.List;

/** Response shape for mapping endpoints. */
public record MappingResponse(
    Long id,
    Long supplierId,
    String name,
    boolean active,
    List<MappingVersionResponse> versions,
    Instant createdAt,
    Instant updatedAt) {

  static MappingResponse from(Mapping m, List<MappingVersion> versions) {
    return new MappingResponse(
        m.getId(),
        m.getSupplierId(),
        m.getName(),
        m.isActive(),
        versions.stream().map(MappingVersionResponse::from).toList(),
        m.getCreatedAt(),
        m.getUpdatedAt());
  }
}
