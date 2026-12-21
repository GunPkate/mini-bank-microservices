-- Optimistic locking: UPDATE ... WHERE id = ? AND version = ?. If two instances try to resolve the same
-- UNKNOWN transfer, the second update matches 0 rows and is rejected instead of overwriting the first.
ALTER TABLE transfer ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
