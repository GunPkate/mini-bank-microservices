package com.minibank.transfer.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minibank.transfer.domain.Transfer;
import com.minibank.transfer.observability.CorrelationId;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

/** Turns a transfer status change into an outbox row. Call it inside the transaction that saves the transfer. */
@Component
public class OutboxWriter {

    public static final String AGGREGATE_TYPE = "Transfer";

    private final OutboxRepository repository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public OutboxWriter(OutboxRepository repository, ObjectMapper objectMapper, Clock clock) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public OutboxEvent transferStatusChanged(Transfer transfer) {
        String eventType = eventTypeFor(transfer);
        UUID eventId = UUID.randomUUID();
        TransferEventPayload payload = new TransferEventPayload(
                eventId.toString(),
                eventType,
                transfer.getId().toString(),
                transfer.getFromAccount(),
                transfer.getToAccount(),
                transfer.getAmount().toPlainString(),
                transfer.getStatus().name(),
                transfer.getFailureCode(),
                Instant.now(clock).toString());
        OutboxEvent event = OutboxEvent.create(eventId, AGGREGATE_TYPE, transfer.getId().toString(),
                eventType, toJson(payload), MDC.get(CorrelationId.MDC_KEY), clock);   // null outside a request
        return repository.save(event);
    }

    static String eventTypeFor(Transfer transfer) {
        switch (transfer.getStatus()) {
            case COMPLETED: return "TransferCompleted";
            case FAILED:    return "TransferFailed";
            case UNKNOWN:   return "TransferUnknown";
            default:
                throw new IllegalArgumentException("No event for status " + transfer.getStatus());
        }
    }

    private String toJson(TransferEventPayload payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialize transfer event", e);
        }
    }
}
