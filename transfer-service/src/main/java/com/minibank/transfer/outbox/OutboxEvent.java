package com.minibank.transfer.outbox;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

/** One event waiting to be (or already) published. Written together with the change it describes. */
@Entity
@Table(name = "outbox_event")
public class OutboxEvent {

    private static final int MAX_ERROR_LENGTH = 500;

    @Id
    private UUID id;

    @Column(name = "aggregate_type", nullable = false, updatable = false)
    private String aggregateType;

    @Column(name = "aggregate_id", nullable = false, updatable = false)
    private String aggregateId;

    @Column(name = "event_type", nullable = false, updatable = false)
    private String eventType;

    @Column(nullable = false, updatable = false)
    private String payload;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "last_error")
    private String lastError;

    @Column(name = "correlation_id", updatable = false)
    private String correlationId;

    protected OutboxEvent() {
        // for JPA
    }

    public static OutboxEvent create(UUID id, String aggregateType, String aggregateId,
                                     String eventType, String payload, Clock clock) {
        return create(id, aggregateType, aggregateId, eventType, payload, null, clock);
    }

    public static OutboxEvent create(UUID id, String aggregateType, String aggregateId,
                                     String eventType, String payload, String correlationId, Clock clock) {
        OutboxEvent e = new OutboxEvent();
        e.id = id;
        e.aggregateType = aggregateType;
        e.aggregateId = aggregateId;
        e.eventType = eventType;
        e.payload = payload;
        e.correlationId = correlationId;
        e.createdAt = Instant.now(clock);
        return e;
    }

    public void markPublished(Clock clock) {
        this.attempts++;
        this.publishedAt = Instant.now(clock);
        this.lastError = null;
    }

    public void markAttemptFailed(String error) {
        this.attempts++;
        this.lastError = error == null ? null
                : error.substring(0, Math.min(error.length(), MAX_ERROR_LENGTH));
    }

    public boolean isPublished()       { return publishedAt != null; }

    public UUID getId()                { return id; }
    public String getAggregateType()   { return aggregateType; }
    public String getAggregateId()     { return aggregateId; }
    public String getEventType()       { return eventType; }
    public String getPayload()         { return payload; }
    public Instant getCreatedAt()      { return createdAt; }
    public Instant getPublishedAt()    { return publishedAt; }
    public int getAttempts()           { return attempts; }
    public String getLastError()       { return lastError; }
    public String getCorrelationId()   { return correlationId; }
}
