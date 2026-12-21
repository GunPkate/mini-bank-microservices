package com.minibank.notification;

import com.minibank.notification.adapter.in.kafka.KafkaErrorHandlingConfig;
import com.minibank.notification.application.port.in.FindNotificationsQuery;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.KafkaTemplate;

import java.time.Duration;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import static org.assertj.core.api.Assertions.assertThat;

/** Real Kafka + real Postgres: duplicate delivery and poison messages. */
@SpringBootTest
@Import({PostgresTestConfig.class, KafkaTestConfig.class})
class NotificationFlowIntegrationTest {

    @Autowired KafkaTemplate<String, String> kafka;
    @Autowired FindNotificationsQuery query;
    @Value("${minibank.kafka.topics.transfer-events}") String topic;
    @Value("${spring.kafka.bootstrap-servers}") String bootstrapServers;

    private static String event(String eventId, String from) {
        return """
                {"schemaVersion":1,"eventId":"%s","eventType":"TransferFailed",
                 "transferId":"%s","fromAccountNo":"%s","toAccountNo":"1000000016",
                 "amount":"300.00","status":"FAILED","failureCode":"INSUFFICIENT_FUNDS",
                 "occurredAt":"2026-12-21T01:00:00Z"}
                """.formatted(eventId, UUID.randomUUID(), from);
    }

    @Test
    void sameEventDeliveredTwiceCreatesOneNotification() throws Exception {
        String eventId = UUID.randomUUID().toString();
        String account = "2000000001";

        kafka.send(topic, "k1", event(eventId, account)).get();
        kafka.send(topic, "k1", event(eventId, account)).get();   // duplicate (at-least-once delivery)

        waitUntil(() -> query.latestFor(account, 10).size() == 1, Duration.ofSeconds(30));
        Thread.sleep(2000);                                        // give the duplicate time to be (not) processed
        assertThat(query.latestFor(account, 10)).hasSize(1);
    }

    @Test
    void poisonMessageGoesToDeadLetterTopicAndDoesNotBlockThePartition() throws Exception {
        String account = "2000000002";
        kafka.send(topic, "k2", "this is not json").get();
        kafka.send(topic, "k2", event(UUID.randomUUID().toString(), account)).get();   // same key = same partition

        waitUntil(() -> query.latestFor(account, 10).size() == 1, Duration.ofSeconds(30));   // not blocked
        assertThat(readOne(topic + KafkaErrorHandlingConfig.DLT_SUFFIX)).isEqualTo("this is not json");
    }

    private String readOne(String dlt) {
        Properties p = new Properties();
        p.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        p.put(ConsumerConfig.GROUP_ID_CONFIG, "dlt-reader-" + UUID.randomUUID());
        p.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        p.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        p.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(p)) {
            consumer.subscribe(List.of(dlt));
            long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
            while (System.nanoTime() < deadline) {
                for (ConsumerRecord<String, String> r : consumer.poll(Duration.ofMillis(500))) {
                    return r.value();
                }
            }
        }
        return null;
    }

    private static void waitUntil(BooleanSupplier condition, Duration timeout) throws InterruptedException {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("condition not met within " + timeout);
            }
            Thread.sleep(200);
        }
    }
}
