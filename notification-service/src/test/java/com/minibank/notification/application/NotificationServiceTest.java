package com.minibank.notification.application;

import com.minibank.notification.application.port.out.NotificationRepository;
import com.minibank.notification.application.port.out.ProcessedEventStore;
import com.minibank.notification.domain.Notification;
import com.minibank.notification.domain.NotificationPolicy;
import com.minibank.notification.domain.TransferEvent;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Hexagonal payoff: the core is tested with in-memory adapters, no Spring, no database, no Kafka. */
class NotificationServiceTest {

    private final InMemoryProcessedEvents processed = new InMemoryProcessedEvents();
    private final InMemoryNotifications repository = new InMemoryNotifications();
    private final List<Notification> sent = new ArrayList<>();
    private final Clock clock = Clock.systemUTC();
    private final NotificationService service = new NotificationService(
            processed, repository, sent::add, new NotificationPolicy(clock), clock);

    private TransferEvent completed() {
        return new TransferEvent(UUID.randomUUID(), "TransferCompleted", UUID.randomUUID(), "1000000008",
                "1000000016", new BigDecimal("300.00"), "COMPLETED", null, Instant.now());
    }

    @Test
    void newEventStoresAndSendsNotifications() {
        assertThat(service.handle(completed())).isTrue();

        assertThat(repository.rows).hasSize(2);
        assertThat(sent).hasSize(2);
    }

    @Test
    void duplicateDeliveryIsIgnored() {
        TransferEvent event = completed();

        service.handle(event);
        boolean second = service.handle(event);   // Kafka redelivered the same event

        assertThat(second).isFalse();
        assertThat(repository.rows).hasSize(2);   // not 4
        assertThat(sent).hasSize(2);
    }

    @Test
    void limitIsClampedToProtectTheDatabase() {
        service.latestFor("1000000008", 10_000);
        assertThat(repository.lastLimit).isEqualTo(NotificationService.MAX_LIMIT);
    }

    static class InMemoryProcessedEvents implements ProcessedEventStore {
        final Set<UUID> ids = new HashSet<>();

        @Override
        public boolean markProcessed(UUID eventId, Instant at) {
            return ids.add(eventId);
        }
    }

    static class InMemoryNotifications implements NotificationRepository {
        final List<Notification> rows = new ArrayList<>();
        int lastLimit;

        @Override
        public void saveAll(List<Notification> notifications) {
            rows.addAll(notifications);
        }

        @Override
        public List<Notification> findLatestByAccountNo(String accountNo, int limit) {
            lastLimit = limit;
            return rows.stream().filter(n -> n.accountNo().equals(accountNo)).limit(limit).toList();
        }
    }
}
