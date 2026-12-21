-- Idempotent money movement: transfer-service sends its transfer id as "reference". A reference can be
-- posted only once (primary key), in the same transaction as the balance changes. A retry of the same
-- transfer (e.g. after a timeout) finds the row and does not move the money again.
CREATE TABLE posted_transfer (
    reference    UUID           PRIMARY KEY,
    from_account VARCHAR(10)    NOT NULL,
    to_account   VARCHAR(10)    NOT NULL,
    amount       NUMERIC(19, 2) NOT NULL,
    posted_at    TIMESTAMPTZ    NOT NULL
);
