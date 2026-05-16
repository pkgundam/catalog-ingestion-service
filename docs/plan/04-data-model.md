# 04 — Data Model

PostgreSQL 16. All tables use `BIGSERIAL` surrogate keys except where noted (`product.product_id` uses the supplier-provided business key). Timestamps are `TIMESTAMPTZ`. JSON columns use `jsonb`.

## Entities

### supplier
- `id: bigserial` — PK
- `code: text` — unique, supplier short code (e.g., `supplier-001`)
- `name: text`
- `active: boolean` — soft-delete flag
- `created_at: timestamptz`
- `updated_at: timestamptz`

**Indexes:** unique on `code`.

### mapping
- `id: bigserial` — PK
- `supplier_id: bigint` — FK → supplier
- `name: text`
- `active: boolean`
- `created_at: timestamptz`
- `updated_at: timestamptz`

**Indexes:** `(supplier_id, active)`.

### mapping_version
- `id: bigserial` — PK
- `mapping_id: bigint` — FK → mapping (cascade delete)
- `version: int` — monotonic per mapping (1, 2, 3, ...)
- `spec: jsonb` — mapping rules document, see below
- `active: boolean` — exactly one active version per mapping (enforced by partial unique index)
- `created_at: timestamptz`

**Indexes:** unique `(mapping_id, version)`; partial unique `(mapping_id) WHERE active = true`.

**Mapping spec JSON shape (ADR-006):**

```json
{
  "rules": [
    { "source": "vendor.sku",          "target": "productId",          "required": true },
    { "source": "vendor.title",        "target": "name",               "required": true },
    { "source": "vendor.desc",         "target": "description",        "required": false },
    { "source": "vendor.cost",         "target": "price",              "required": true, "transform": "parsePrice" },
    { "source": "vendor.currency",     "target": "currency",           "required": true, "default": "USD" },
    { "source": "vendor.category_code","target": "categoryId",         "required": true, "transform": "lookupCategory" },
    { "source": "vendor.image_url",    "target": "media.primaryImage", "required": false }
  ],
  "allowedCategories": ["APPAREL", "ELECTRONICS", "HOME"]
}
```

Supported `transform` values for v1: `parsePrice`, `lookupCategory`, `trim`, `lowercase`. Unknown transforms cause a validation error at mapping save time, not at ingestion time.

### ingestion_job
- `id: bigserial` — PK
- `supplier_id: bigint` — FK → supplier
- `mapping_id: bigint` — FK → mapping
- `mapping_version_id: bigint` — FK → mapping_version
- `file_key: text` — opaque key from `FileStorage`
- `file_name: text` — original filename for logs
- `status: text` — enum: `PENDING`, `RUNNING`, `COMPLETED`, `COMPLETED_WITH_ERRORS`, `FAILED`, `STALE`
- `total_rows: int` — populated as worker progresses
- `success_count: int`
- `error_count: int`
- `correlation_id: text`
- `started_at: timestamptz`
- `completed_at: timestamptz` — nullable
- `created_at: timestamptz`
- `updated_at: timestamptz`

**Indexes:** `(supplier_id, created_at desc)`, `(status)`, `(correlation_id)`.

### validation_error
- `id: bigserial` — PK
- `ingestion_job_id: bigint` — FK → ingestion_job (cascade delete)
- `row_number: int` — 1-indexed row in source file
- `error_code: text` — e.g., `PRICE_PARSE_FAILED`, `MISSING_REQUIRED_FIELD`
- `field_path: text` — canonical target path, e.g., `price`, `media.primaryImage`
- `message: text`
- `raw_row: jsonb` — the row as parsed from the CSV
- `created_at: timestamptz`

**Indexes:** `(ingestion_job_id, row_number)`, `(error_code)`.

### product
- `product_id: text` — PK; supplier-provided business key
- `supplier_id: bigint` — FK → supplier
- `source_mapping_version_id: bigint` — FK → mapping_version; which version produced this row
- `name: text`
- `description: text` — nullable
- `price: numeric(12,2)`
- `currency: char(3)`
- `category_id: text`
- `primary_image: text` — nullable
- `attributes: jsonb` — unstructured vendor extras
- `status: text` — enum: `ACTIVE`, `INACTIVE`
- `created_at: timestamptz`
- `updated_at: timestamptz`

**Indexes:** `(supplier_id)`, `(category_id)`, GIN on `attributes`, trigram on `name` for search.

**Relationships:** belongs to `supplier`; traced via `source_mapping_version_id`.

**Notes:** Upserts on `product_id` PK; `updated_at` set on each upsert. No soft-delete; status flag suffices.

### catalog_publish_job
- `id: bigserial` — PK
- `status: text` — enum: `PENDING`, `RUNNING`, `COMPLETED`, `FAILED`
- `total_products: int`
- `published_count: int`
- `failed_count: int`
- `correlation_id: text`
- `simulate: text` — nullable; `timeout` triggers controlled failure
- `started_at: timestamptz`
- `completed_at: timestamptz` — nullable
- `created_at: timestamptz`
- `updated_at: timestamptz`

**Indexes:** `(status)`, `(created_at desc)`.

### incident_record
Minimal table — included because PRD-01 lists it as a core entity. No controller in this milestone; the AI-SRE agent will write rows in a later milestone.

- `id: bigserial` — PK
- `service: text` — service id from PRD-12 catalog
- `environment: text`
- `correlation_id: text`
- `severity: text` — enum: `P1`, `P2`, `P3`, `P4`
- `summary: text`
- `payload: jsonb` — full trigger payload + agent-emitted fields
- `created_at: timestamptz`

**Indexes:** `(correlation_id)`, `(service, created_at desc)`.

## Migration notes

- **Mapping spec schema will evolve.** Each new transform or rule attribute is a forward-compatible JSON change; no schema migration needed unless we add new top-level columns. Document changes in the migration file's header comment.
- **Product attributes.** Stored as `jsonb` precisely because we expect supplier-specific extras. GIN index added at table creation to keep ad-hoc filtering cheap.
- **No `transformation_rule` table.** ADR-006 keeps rules inside `mapping_version.spec`. If rule reuse across mappings becomes a need, extract then — not before.
