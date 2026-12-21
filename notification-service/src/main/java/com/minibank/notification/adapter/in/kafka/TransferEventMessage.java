package com.minibank.notification.adapter.in.kafka;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.minibank.notification.domain.TransferEvent;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * The wire format (docs/events/transfer-events.md, schemaVersion 1). Kept separate from the domain record
 * so a contract change only touches this adapter. Unknown fields are ignored (forward compatible).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TransferEventMessage(
        Integer schemaVersion,
        String eventId,
        String eventType,
        String transferId,
        String fromAccountNo,
        String toAccountNo,
        String amount,
        String status,
        String failureCode,
        String occurredAt) {

    /** @throws InvalidEventException if a required field is missing or malformed (not worth retrying) */
    public TransferEvent toDomain() {
        try {
            return new TransferEvent(
                    UUID.fromString(eventId),
                    eventType,
                    UUID.fromString(transferId),
                    fromAccountNo,
                    toAccountNo,
                    new BigDecimal(amount),
                    status,
                    failureCode,
                    Instant.parse(occurredAt));
        } catch (RuntimeException e) {   // NullPointer, IllegalArgument, NumberFormat, DateTimeParse
            throw new InvalidEventException("Invalid transfer event " + eventId + ": " + e.getMessage(), e);
        }
    }
}
