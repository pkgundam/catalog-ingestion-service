CREATE TABLE catalog_publish_job (
    id               BIGSERIAL    PRIMARY KEY,
    status           VARCHAR(50)  NOT NULL DEFAULT 'PENDING',
    simulate         TEXT,
    total_products   INT          NOT NULL DEFAULT 0,
    published_count  INT          NOT NULL DEFAULT 0,
    correlation_id   VARCHAR(255),
    error_code       VARCHAR(100),
    error_message    TEXT,
    started_at       TIMESTAMPTZ,
    completed_at     TIMESTAMPTZ,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);
