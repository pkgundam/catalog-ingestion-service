-- V3: mapping + mapping_version tables.
-- Partial unique index on mapping_version enforces exactly-one-active invariant at the DB level.
CREATE TABLE mapping (
    id          BIGSERIAL   PRIMARY KEY,
    supplier_id BIGINT      NOT NULL REFERENCES supplier (id) ON DELETE CASCADE,
    name        TEXT        NOT NULL,
    active      BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX ix_mapping_supplier_active ON mapping (supplier_id, active);

CREATE TABLE mapping_version (
    id         BIGSERIAL   PRIMARY KEY,
    mapping_id BIGINT      NOT NULL REFERENCES mapping (id) ON DELETE CASCADE,
    version    INT         NOT NULL,
    spec       JSONB       NOT NULL,
    active     BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX ux_mapping_version ON mapping_version (mapping_id, version);
CREATE UNIQUE INDEX uix_mapping_version_active ON mapping_version (mapping_id) WHERE active = true;
