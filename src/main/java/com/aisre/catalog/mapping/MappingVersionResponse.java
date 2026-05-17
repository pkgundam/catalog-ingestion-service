package com.aisre.catalog.mapping;

import java.time.Instant;

/** Response shape for a single {@link MappingVersion}. */
public record MappingVersionResponse(
    Long id, Long mappingId, int version, MappingSpec spec, boolean active, Instant createdAt) {

  static MappingVersionResponse from(MappingVersion v) {
    return new MappingVersionResponse(
        v.getId(), v.getMappingId(), v.getVersion(), v.getSpec(), v.isActive(), v.getCreatedAt());
  }
}
