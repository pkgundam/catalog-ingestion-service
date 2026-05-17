-- Products table. product_id is a supplier-provided text PK (business key); upserts use ON CONFLICT.
-- Trigram index on name enables efficient LIKE '%...%' search (POC substring search).
-- GIN index on attributes enables cheap jsonb containment queries for downstream filtering.

CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE TABLE product (
    product_id                TEXT          NOT NULL PRIMARY KEY,
    supplier_id               BIGINT        NOT NULL REFERENCES supplier (id) ON DELETE CASCADE,
    source_mapping_version_id BIGINT        REFERENCES mapping_version (id),
    name                      TEXT          NOT NULL,
    description               TEXT,
    price                     NUMERIC(12,2) NOT NULL,
    currency                  VARCHAR(3)    NOT NULL,
    category_id               TEXT          NOT NULL,
    primary_image             TEXT,
    attributes                JSONB         NOT NULL DEFAULT '{}',
    status                    TEXT          NOT NULL DEFAULT 'ACTIVE',
    created_at                TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    updated_at                TIMESTAMPTZ   NOT NULL DEFAULT NOW()
);

CREATE INDEX ix_product_supplier  ON product (supplier_id);
CREATE INDEX ix_product_category  ON product (category_id);
CREATE INDEX ix_product_attrs_gin ON product USING GIN (attributes);
CREATE INDEX ix_product_name_trgm ON product USING GIN (name gin_trgm_ops);
