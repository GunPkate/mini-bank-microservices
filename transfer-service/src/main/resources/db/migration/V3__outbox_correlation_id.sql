-- Forward-only change: the request's correlation id travels with the event into Kafka headers
ALTER TABLE outbox_event ADD COLUMN correlation_id VARCHAR(64);
