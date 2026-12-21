package com.minibank.notification.adapter.in.kafka;

import com.minibank.notification.application.port.in.HandleTransferEventUseCase;
import com.minibank.notification.domain.TransferEvent;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import com.minibank.notification.observability.CorrelationId;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.nio.charset.StandardCharsets;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TransferEventListenerTest {

    static final String VALID = """
            {"schemaVersion":1,"eventId":"8f0c2b0e-6a4e-4f7f-9a51-1c3a2f0d9e11","eventType":"TransferFailed",
             "transferId":"1b9d6bcd-bbfd-4b2d-9b5d-ab8dfbbd4bed","fromAccountNo":"1000000008",
             "toAccountNo":"1000000016","amount":"300.00","status":"FAILED","failureCode":"INSUFFICIENT_FUNDS",
             "occurredAt":"2026-12-21T01:00:00Z","someFutureField":"ignored"}
            """;

    private final List<TransferEvent> handled = new ArrayList<>();
    private final List<String> correlationIds = new ArrayList<>();
    private final HandleTransferEventUseCase useCase = e -> {
        correlationIds.add(MDC.get(CorrelationId.MDC_KEY));
        return handled.add(e);
    };
    private final TransferEventListener listener = new TransferEventListener(useCase, JsonMapper.builder().build());

    private static ConsumerRecord<String, String> record(String value) {
        return new ConsumerRecord<>("transfer-events", 0, 42L, "key", value);
    }

    @Test
    void contractJsonIsMappedToTheDomainEvent() {
        listener.onTransferEvent(record(VALID));

        assertThat(handled).singleElement().satisfies(e -> {
            assertThat(e.eventId()).hasToString("8f0c2b0e-6a4e-4f7f-9a51-1c3a2f0d9e11");
            assertThat(e.amount()).isEqualByComparingTo("300.00");
            assertThat(e.failureCode()).isEqualTo("INSUFFICIENT_FUNDS");
        });
    }

    @Test
    void unreadableJsonIsAPoisonPill() {
        assertThatThrownBy(() -> listener.onTransferEvent(record("not json")))
                .isInstanceOf(InvalidEventException.class);
        assertThat(handled).isEmpty();
    }

    @Test
    void missingRequiredFieldIsAPoisonPill() {
        String noAmount = VALID.replace("\"amount\":\"300.00\",", "");
        assertThatThrownBy(() -> listener.onTransferEvent(record(noAmount)))
                .isInstanceOf(InvalidEventException.class);
    }

    @Test
    void correlationIdFromKafkaHeaderIsInTheMdcWhileHandling() {
        ConsumerRecord<String, String> r = record(VALID);
        r.headers().add(CorrelationId.MDC_KEY, "corr-from-transfer".getBytes(StandardCharsets.UTF_8));

        listener.onTransferEvent(r);

        assertThat(correlationIds).containsExactly("corr-from-transfer");
        assertThat(MDC.get(CorrelationId.MDC_KEY)).isNull();     // cleared afterwards
    }
}
