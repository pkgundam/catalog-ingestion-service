-- Incident record table for forward-compatibility with the AI-SRE milestone.
-- The AI-SRE service will write to this table; this milestone only lays down the schema.
CREATE TABLE incident_record (
    id               BIGSERIAL    PRIMARY KEY,
    service_id       VARCHAR(255) NOT NULL,
    correlation_id   VARCHAR(255),
    error_code       VARCHAR(100) NOT NULL,
    severity         VARCHAR(50)  NOT NULL,
    title            TEXT         NOT NULL,
    description      TEXT,
    source_event     JSONB,
    resolved_at      TIMESTAMPTZ,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX ix_incident_service   ON incident_record (service_id, created_at DESC);
CREATE INDEX ix_incident_error_code ON incident_record (error_code);
CREATE INDEX ix_incident_severity   ON incident_record (severity);
