CREATE TABLE transfer (
    id              UUID           PRIMARY KEY,
    idempotency_key VARCHAR(64)    NOT NULL UNIQUE,   -- backstop: a retried request can never create a second row
    from_account    VARCHAR(10)    NOT NULL,
    to_account      VARCHAR(10)    NOT NULL,
    amount          NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    status          VARCHAR(20)    NOT NULL,          -- PENDING, COMPLETED, FAILED, UNKNOWN
    failure_code    VARCHAR(50),
    created_at      TIMESTAMPTZ    NOT NULL,
    updated_at      TIMESTAMPTZ    NOT NULL
);

CREATE INDEX idx_transfer_from_account ON transfer (from_account, created_at DESC);
