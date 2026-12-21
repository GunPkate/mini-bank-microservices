package com.minibank.notification.adapter.in.kafka;

import com.minibank.notification.application.port.in.HandleTransferEventUseCase;
import com.minibank.notification.domain.TransferEvent;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** Driving adapter: Kafka record -> domain event -> use case. Contains no business logic. */
@Component
public class TransferEventListener {

    private static final Logger log = LoggerFactory.getLogger(TransferEventListener.class);

    private final HandleTransferEventUseCase useCase;
    private final JsonMapper jsonMapper;   // Jackson 3 (Boot 4)

    public TransferEventListener(HandleTransferEventUseCase useCase, JsonMapper jsonMapper) {
        this.useCase = useCase;
        this.jsonMapper = jsonMapper;
    }

    @KafkaListener(topics = "${minibank.kafka.topics.transfer-events}")
    public void onTransferEvent(ConsumerRecord<String, String> record) {
        TransferEvent event = parse(record);
        boolean processed = useCase.handle(event);
        if (processed) {
            log.info("Handled {} {} for transfer {}", event.eventType(), event.eventId(), event.transferId());
        } else {
            log.info("Skipped duplicate event {} (partition {}, offset {})",
                    event.eventId(), record.partition(), record.offset());
        }
    }

    private TransferEvent parse(ConsumerRecord<String, String> record) {
        try {
            return jsonMapper.readValue(record.value(), TransferEventMessage.class).toDomain();
        } catch (JacksonException e) {
            throw new InvalidEventException("Unreadable message at offset " + record.offset(), e);
        }
    }
}
