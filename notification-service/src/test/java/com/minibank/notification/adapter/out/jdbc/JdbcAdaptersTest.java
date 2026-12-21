package com.minibank.notification.adapter.out.jdbc;

import com.minibank.notification.PostgresTestConfig;
import com.minibank.notification.domain.Notification;
import com.minibank.notification.domain.NotificationType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Slice test: only JDBC + Flyway + the two adapters, against real Postgres. Each test rolls back. */
@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)   // use the container, not H2
@Import({PostgresTestConfig.class, JdbcNotificationRepository.class, JdbcProcessedEventStore.class})
class JdbcAdaptersTest {

    @Autowired JdbcNotificationRepository notifications;
    @Autowired JdbcProcessedEventStore processedEvents;

    @Test
    void sameEventIdCanBeMarkedProcessedOnlyOnce() {
        UUID eventId = UUID.randomUUID();

        assertThat(processedEvents.markProcessed(eventId, Instant.now())).isTrue();
        assertThat(processedEvents.markProcessed(eventId, Instant.now())).isFalse();
    }

    @Test
    void savesAndReadsBackNewestFirstWithLimit() {
        UUID eventId = UUID.randomUUID();
        processedEvents.markProcessed(eventId, Instant.now());   // FK: notification.event_id -> processed_event
        Instant t0 = Instant.parse("2026-12-21T01:00:00Z");
        notifications.saveAll(List.of(
                notification(eventId, "1000000008", "300.00", t0),
                notification(eventId, "1000000008", "10.50", t0.plusSeconds(60)),
                notification(eventId, "1000000008", "1.00", t0.plusSeconds(120)),
                notification(eventId, "1000000016", "300.00", t0)));

        List<Notification> latest = notifications.findLatestByAccountNo("1000000008", 2);

        assertThat(latest).hasSize(2);
        assertThat(latest.get(0).createdAt()).isEqualTo(t0.plusSeconds(120));     // newest first
        assertThat(latest.get(1).amount()).isEqualByComparingTo("10.50");
        assertThat(latest.get(0).type()).isEqualTo(NotificationType.DEBIT);       // RowMapper maps the enum back
    }

    private static Notification notification(UUID eventId, String accountNo, String amount, Instant at) {
        return new Notification(UUID.randomUUID(), eventId, UUID.randomUUID(), accountNo, NotificationType.DEBIT,
                new BigDecimal(amount), "test", at);
    }
}
