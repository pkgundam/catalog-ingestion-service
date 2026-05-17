package com.aisre.catalog.product;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * JDBC-based product upsert. Uses {@code INSERT … ON CONFLICT (product_id) DO UPDATE} so that
 * repeated ingestion of the same product refreshes mutable fields and {@code updated_at}.
 *
 * <p>The {@code attributes} jsonb column is set by casting the JSON string in SQL to avoid a
 * compile-time dependency on the runtime-only Postgres JDBC driver.
 */
@Repository
public class ProductUpsertDao {

  private static final String UPSERT_SQL =
      """
      INSERT INTO product
        (product_id, supplier_id, source_mapping_version_id, name, description,
         price, currency, category_id, primary_image, attributes, status,
         created_at, updated_at)
      VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb), ?, NOW(), NOW())
      ON CONFLICT (product_id) DO UPDATE SET
        supplier_id               = EXCLUDED.supplier_id,
        source_mapping_version_id = EXCLUDED.source_mapping_version_id,
        name                      = EXCLUDED.name,
        description               = EXCLUDED.description,
        price                     = EXCLUDED.price,
        currency                  = EXCLUDED.currency,
        category_id               = EXCLUDED.category_id,
        primary_image             = EXCLUDED.primary_image,
        attributes                = EXCLUDED.attributes,
        status                    = EXCLUDED.status,
        updated_at                = NOW()
      """;

  private final JdbcTemplate jdbc;
  private final ObjectMapper objectMapper;

  public ProductUpsertDao(JdbcTemplate jdbc, ObjectMapper objectMapper) {
    this.jdbc = jdbc;
    this.objectMapper = objectMapper;
  }

  public void upsert(ProductUpsertRequest req) {
    jdbc.update(
        UPSERT_SQL,
        req.productId(),
        req.supplierId(),
        req.sourceMappingVersionId(),
        req.name(),
        req.description(),
        req.price(),
        req.currency(),
        req.categoryId(),
        req.primaryImage(),
        toJson(req.attributes()),
        req.status());
  }

  private String toJson(Map<String, Object> attrs) {
    try {
      return objectMapper.writeValueAsString(attrs != null ? attrs : Map.of());
    } catch (JsonProcessingException e) {
      throw new IllegalArgumentException("Failed to serialize attributes to JSON", e);
    }
  }
}
