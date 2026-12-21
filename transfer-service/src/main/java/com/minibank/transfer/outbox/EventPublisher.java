package com.minibank.transfer.outbox;

/**
 * Port to the message broker. The outbox logic does not know about Kafka;
 * {@code messaging.KafkaEventPublisher} is the adapter. Tests use a fake.
 */
public interface EventPublisher {

    /** Publishes synchronously: returns only when the broker has acknowledged, throws otherwise. */
    void publish(OutboxEvent event) throws Exception;
}
