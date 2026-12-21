-- Transactional outbox: an event row is written in the SAME transaction as the transfer status change,
-- so "status changed" and "event will be published" can never disagree. OutboxRelay publishes rows to Kafka.
CREATE TABLE outbox_event (
    id             UUID         PRIMARY KEY,           -- also the eventId consumers use to deduplicate
    aggregate_type VARCHAR(50)  NOT NULL,               -- 'Transfer'
    aggregate_id   VARCHAR(64)  NOT NULL,               -- transfer id, used as the Kafka key (ordering per transfer)
    event_type     VARCHAR(50)  NOT NULL,               -- TransferCompleted, TransferFailed, TransferUnknown
    payload        TEXT         NOT NULL,               -- JSON, see docs/events/transfer-events.md
    created_at     TIMESTAMPTZ  NOT NULL,
    published_at   TIMESTAMPTZ,                         -- NULL = not yet published
    attempts       INT          NOT NULL DEFAULT 0,
    last_error     VARCHAR(500)
);

-- The relay only ever looks for unpublished rows, oldest first: a partial index keeps that cheap
CREATE INDEX idx_outbox_unpublished ON outbox_event (created_at) WHERE published_at IS NULL;
