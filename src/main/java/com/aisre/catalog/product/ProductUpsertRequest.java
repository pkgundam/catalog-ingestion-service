package com.aisre.catalog.product;

import java.math.BigDecimal;
import java.util.Map;

/** Input for {@link ProductUpsertDao#upsert}. Used by the ingestion worker (T-011b). */
public record ProductUpsertRequest(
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
    String status) {}
