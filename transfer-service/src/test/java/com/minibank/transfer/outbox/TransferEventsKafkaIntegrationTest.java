package com.minibank.transfer.outbox;

import com.minibank.transfer.AbstractIntegrationTest;
import com.minibank.transfer.client.AccountClient;
import com.minibank.transfer.client.AccountTransferResult;
import com.minibank.transfer.domain.Transfer;
import com.minibank.transfer.messaging.KafkaEventPublisher;
import com.minibank.transfer.service.TransferService;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Properties;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

/** Full path: transfer saved + outbox row in one transaction -> relay -> real Kafka broker. */
@SpringBootTest(properties = "outbox.relay.fixed-delay-ms=200")
class TransferEventsKafkaIntegrationTest extends AbstractIntegrationTest {

    @Autowired TransferService service;
    @Autowired OutboxRepository outbox;
    @Value("${minibank.kafka.topics.transfer-events}") String topic;

    @MockBean AccountClient accountClient;

    @Test
    void completedTransferIsPublishedOnceWithTransferIdAsKey() throws Exception {
        given(accountClient.transfer(any(), any(), any(), any())).willReturn(AccountTransferResult.completed());

        Transfer t = service.createTransfer(UUID.randomUUID().toString(), "1000000008", "1000000016",
                new BigDecimal("300.00"));

        ConsumerRecord<String, String> record = pollForKey(t.getId().toString(), Duration.ofSeconds(30));
        assertThat(record).as("event for transfer %s on %s", t.getId(), topic).isNotNull();
        assertThat(record.value()).contains("\"eventType\":\"TransferCompleted\"", "\"amount\":\"300.00\"");
        assertThat(new String(record.headers().lastHeader(KafkaEventPublisher.HEADER_EVENT_TYPE).value(),
                StandardCharsets.UTF_8)).isEqualTo("TransferCompleted");

        // ...and the outbox row is marked published, so the relay will not send it again
        waitUntil(() -> outbox.findAll().stream()
                .filter(e -> e.getAggregateId().equals(t.getId().toString()))
                .allMatch(OutboxEvent::isPublished), Duration.ofSeconds(10));
    }

    private ConsumerRecord<String, String> pollForKey(String key, Duration timeout) {
        Properties props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID());
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());

        long deadline = System.nanoTime() + timeout.toNanos();
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(props)) {
            consumer.subscribe(List.of(topic));
            while (System.nanoTime() < deadline) {
                for (ConsumerRecord<String, String> r : consumer.poll(Duration.ofMillis(500))) {
                    if (key.equals(r.key())) {
                        return r;
                    }
                }
            }
        }
        return null;
    }

    private static void waitUntil(java.util.function.BooleanSupplier condition, Duration timeout)
            throws InterruptedException {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("condition not met within " + timeout);
            }
            Thread.sleep(100);
        }
    }
}
