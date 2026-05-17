-- V2: supplier table. Unique index on code enforces the business key constraint
-- at the DB level; the service layer also checks before insert for a cleaner error.
CREATE TABLE supplier (
    id         BIGSERIAL    PRIMARY KEY,
    code       TEXT         NOT NULL,
    name       TEXT         NOT NULL,
    active     BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX ux_supplier_code ON supplier (code);
