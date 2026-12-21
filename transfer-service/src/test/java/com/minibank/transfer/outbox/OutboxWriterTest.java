package com.minibank.transfer.outbox;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minibank.transfer.domain.Transfer;
import com.minibank.transfer.observability.CorrelationId;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

class OutboxWriterTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-21T01:00:00Z"), ZoneOffset.UTC);
    private final OutboxRepository repository = mock(OutboxRepository.class);
    private final ObjectMapper mapper = new ObjectMapper();
    private final OutboxWriter writer = new OutboxWriter(repository, mapper, clock);

    private Transfer transfer() {
        return Transfer.initiate("key-1", "1000000008", "1000000016", new BigDecimal("300.00"), clock);
    }

    @Test
    void failedTransferBecomesTransferFailedEventMatchingTheContract() throws Exception {
        given(repository.save(any(OutboxEvent.class))).willAnswer(inv -> inv.getArgument(0));
        Transfer t = transfer();
        t.markFailed("INSUFFICIENT_FUNDS", clock);

        OutboxEvent event = writer.transferStatusChanged(t);

        assertThat(event.getEventType()).isEqualTo("TransferFailed");
        assertThat(event.getAggregateId()).isEqualTo(t.getId().toString());
        JsonNode json = mapper.readTree(event.getPayload());
        assertThat(json.get("schemaVersion").asInt()).isEqualTo(1);
        assertThat(json.get("eventId").asText()).isEqualTo(event.getId().toString());
        assertThat(json.get("transferId").asText()).isEqualTo(t.getId().toString());
        assertThat(json.get("amount").asText()).isEqualTo("300.00");          // string, not a float
        assertThat(json.get("status").asText()).isEqualTo("FAILED");
        assertThat(json.get("failureCode").asText()).isEqualTo("INSUFFICIENT_FUNDS");
        assertThat(json.get("occurredAt").asText()).isEqualTo("2026-12-21T01:00:00Z");
    }

    @Test
    void completedEventHasNoFailureCode() throws Exception {
        given(repository.save(any(OutboxEvent.class))).willAnswer(inv -> inv.getArgument(0));
        Transfer t = transfer();
        t.markCompleted(clock);

        JsonNode json = mapper.readTree(writer.transferStatusChanged(t).getPayload());

        assertThat(json.get("eventType").asText()).isEqualTo("TransferCompleted");
        assertThat(json.has("failureCode")).isFalse();
    }

    @Test
    void pendingTransferHasNoEvent() {
        assertThatThrownBy(() -> writer.transferStatusChanged(transfer()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void correlationIdOfTheRequestIsStoredWithTheEvent() {
        given(repository.save(any(OutboxEvent.class))).willAnswer(inv -> inv.getArgument(0));
        Transfer t = transfer();
        t.markCompleted(clock);
        MDC.put(CorrelationId.MDC_KEY, "corr-42");
        try {
            assertThat(writer.transferStatusChanged(t).getCorrelationId()).isEqualTo("corr-42");
        } finally {
            MDC.remove(CorrelationId.MDC_KEY);
        }
    }
}
