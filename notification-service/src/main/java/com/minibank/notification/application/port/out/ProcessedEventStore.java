package com.minibank.notification.application.port.out;

import java.time.Instant;
import java.util.UUID;

/** Driven port: remembers which events were handled (idempotent consumer). */
public interface ProcessedEventStore {

    /** Atomically records the event id. @return false if it was already recorded. */
    boolean markProcessed(UUID eventId, Instant at);
}
