-- Idempotent consumer: an event id can be inserted only once. Inserting it in the same transaction
-- as the notifications makes "processed" and "notifications saved" atomic.
CREATE TABLE processed_event (
    event_id     UUID        PRIMARY KEY,
    processed_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE notification (
    id          UUID           PRIMARY KEY,
    event_id    UUID           NOT NULL REFERENCES processed_event (event_id),
    transfer_id UUID           NOT NULL,
    account_no  VARCHAR(10)    NOT NULL,
    type        VARCHAR(20)    NOT NULL,     -- DEBIT, CREDIT, TRANSFER_FAILED, TRANSFER_PENDING
    amount      NUMERIC(19, 2) NOT NULL,
    message     VARCHAR(500)   NOT NULL,
    created_at  TIMESTAMPTZ    NOT NULL
);

-- "Latest notifications for an account" is the only query
CREATE INDEX idx_notification_account ON notification (account_no, created_at DESC);
