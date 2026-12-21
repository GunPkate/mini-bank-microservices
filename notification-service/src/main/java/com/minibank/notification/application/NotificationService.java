package com.minibank.notification.application;

import com.minibank.notification.application.port.in.FindNotificationsQuery;
import com.minibank.notification.application.port.in.HandleTransferEventUseCase;
import com.minibank.notification.application.port.out.NotificationRepository;
import com.minibank.notification.application.port.out.NotificationSender;
import com.minibank.notification.application.port.out.ProcessedEventStore;
import com.minibank.notification.domain.Notification;
import com.minibank.notification.domain.NotificationPolicy;
import com.minibank.notification.domain.TransferEvent;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Application service: orchestrates the ports, holds no business rules itself (those are in NotificationPolicy)
 * and has no framework annotations. Transactions are added around it in config (see ApplicationConfig).
 */
public class NotificationService implements HandleTransferEventUseCase, FindNotificationsQuery {

    static final int MAX_LIMIT = 100;

    private final ProcessedEventStore processedEvents;
    private final NotificationRepository notifications;
    private final NotificationSender sender;
    private final NotificationPolicy policy;
    private final Clock clock;

    public NotificationService(ProcessedEventStore processedEvents, NotificationRepository notifications,
                               NotificationSender sender, NotificationPolicy policy, Clock clock) {
        this.processedEvents = processedEvents;
        this.notifications = notifications;
        this.sender = sender;
        this.policy = policy;
        this.clock = clock;
    }

    @Override
    public boolean handle(TransferEvent event) {
        // 1. Duplicate? Kafka delivers at least once, so the same event can arrive again
        if (!processedEvents.markProcessed(event.eventId(), Instant.now(clock))) {
            return false;
        }
        // 2. Decide and store (same transaction as step 1)
        List<Notification> created = policy.notificationsFor(event);
        notifications.saveAll(created);
        // 3. Deliver. A real push/SMS provider would get its own outbox + retries; here it only logs
        created.forEach(sender::send);
        return true;
    }

    @Override
    public List<Notification> latestFor(String accountNo, int limit) {
        return notifications.findLatestByAccountNo(accountNo, Math.max(1, Math.min(limit, MAX_LIMIT)));
    }
}
