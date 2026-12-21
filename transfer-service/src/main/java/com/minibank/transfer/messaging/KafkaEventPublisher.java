package com.minibank.transfer.messaging;

import com.minibank.transfer.outbox.EventPublisher;
import com.minibank.transfer.observability.CorrelationId;
import com.minibank.transfer.outbox.OutboxEvent;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/** Kafka adapter for the outbox. Key = transfer id, so all events of one transfer land in one partition, in order. */
@Component
public class KafkaEventPublisher implements EventPublisher {

    public static final String HEADER_EVENT_ID = "eventId";
    public static final String HEADER_EVENT_TYPE = "eventType";

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final String topic;
    private final long sendTimeoutMs;

    public KafkaEventPublisher(KafkaTemplate<String, String> kafkaTemplate,
                               @Value("${minibank.kafka.topics.transfer-events}") String topic,
                               @Value("${minibank.kafka.send-timeout-ms:10000}") long sendTimeoutMs) {
        this.kafkaTemplate = kafkaTemplate;
        this.topic = topic;
        this.sendTimeoutMs = sendTimeoutMs;
    }

    @Override
    public void publish(OutboxEvent event) throws Exception {
        ProducerRecord<String, String> record = new ProducerRecord<>(topic, event.getAggregateId(), event.getPayload());
        record.headers().add(HEADER_EVENT_ID, event.getId().toString().getBytes(StandardCharsets.UTF_8));
        record.headers().add(HEADER_EVENT_TYPE, event.getEventType().getBytes(StandardCharsets.UTF_8));
        if (event.getCorrelationId() != null) {
            // the relay runs on a scheduler thread: the id comes from the row, not from the MDC
            record.headers().add(CorrelationId.MDC_KEY, event.getCorrelationId().getBytes(StandardCharsets.UTF_8));
        }
        // Wait for the broker's ack (acks=all): only then may the row be marked published
        kafkaTemplate.send(record).get(sendTimeoutMs, TimeUnit.MILLISECONDS);
    }
}
