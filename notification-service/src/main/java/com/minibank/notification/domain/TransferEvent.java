package com.minibank.notification.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** What the domain needs from a transfer event. The Kafka adapter builds it from the JSON contract. */
public record TransferEvent(
        UUID eventId,
        String eventType,
        UUID transferId,
        String fromAccountNo,
        String toAccountNo,
        BigDecimal amount,
        String status,
        String failureCode,
        Instant occurredAt) {

    public TransferEvent {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(eventType, "eventType");
        Objects.requireNonNull(transferId, "transferId");
        Objects.requireNonNull(fromAccountNo, "fromAccountNo");
        Objects.requireNonNull(toAccountNo, "toAccountNo");
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(occurredAt, "occurredAt");
    }
}
