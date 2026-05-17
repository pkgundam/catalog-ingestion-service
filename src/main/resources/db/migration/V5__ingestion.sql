-- Ingestion job tracks the lifecycle of a single supplier file upload.
-- validation_error captures per-row failures for GET /ingestions/{id}/errors (T-013).
-- Both tables created here so T-011b needs no follow-up migration.

CREATE TABLE ingestion_job (
    id                      BIGSERIAL    PRIMARY KEY,
    supplier_id             BIGINT       NOT NULL REFERENCES supplier (id) ON DELETE CASCADE,
    mapping_id              BIGINT       NOT NULL REFERENCES mapping (id) ON DELETE CASCADE,
    mapping_version_id      BIGINT       REFERENCES mapping_version (id),
    file_key                TEXT         NOT NULL,
    file_name               TEXT         NOT NULL,
    status                  TEXT         NOT NULL DEFAULT 'PENDING',
    total_rows              INT          NOT NULL DEFAULT 0,
    success_count           INT          NOT NULL DEFAULT 0,
    error_count             INT          NOT NULL DEFAULT 0,
    correlation_id          TEXT,
    started_at              TIMESTAMPTZ,
    completed_at            TIMESTAMPTZ,
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX ix_ingestion_supplier ON ingestion_job (supplier_id, created_at DESC);
CREATE INDEX ix_ingestion_status   ON ingestion_job (status);
CREATE INDEX ix_ingestion_corr     ON ingestion_job (correlation_id);

CREATE TABLE validation_error (
    id               BIGSERIAL   PRIMARY KEY,
    ingestion_job_id BIGINT      NOT NULL REFERENCES ingestion_job (id) ON DELETE CASCADE,
    row_number       INT         NOT NULL,
    error_code       TEXT        NOT NULL,
    field_path       TEXT,
    message          TEXT        NOT NULL,
    raw_row          JSONB,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX ix_validation_error_job ON validation_error (ingestion_job_id, row_number);
CREATE INDEX ix_validation_error_code ON validation_error (error_code);
