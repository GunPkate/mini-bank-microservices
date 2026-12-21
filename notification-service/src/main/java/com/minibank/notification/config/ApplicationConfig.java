package com.minibank.notification.config;

import com.minibank.notification.application.NotificationService;
import com.minibank.notification.application.port.in.FindNotificationsQuery;
import com.minibank.notification.application.port.in.HandleTransferEventUseCase;
import com.minibank.notification.application.port.out.NotificationRepository;
import com.minibank.notification.application.port.out.NotificationSender;
import com.minibank.notification.application.port.out.ProcessedEventStore;
import com.minibank.notification.domain.NotificationPolicy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Clock;

/**
 * Wiring: the only place that knows both the application core and Spring. The core stays framework-free;
 * the transaction boundary is added here around the use case.
 */
@Configuration
public class ApplicationConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    /**
     * The core is created here but NOT registered as a bean: it implements both ports, and as a bean it would
     * be a second candidate next to the transactional wrapper below.
     */
    private static NotificationService core(ProcessedEventStore processedEvents, NotificationRepository repository,
                                            NotificationSender sender, Clock clock) {
        return new NotificationService(processedEvents, repository, sender, new NotificationPolicy(clock), clock);
    }

    /** "mark processed" + "save notifications" commit together, or the event is retried as a whole. */
    @Bean
    HandleTransferEventUseCase handleTransferEvent(ProcessedEventStore processedEvents, NotificationRepository repository,
                                                   NotificationSender sender, Clock clock, TransactionOperations tx) {
        NotificationService service = core(processedEvents, repository, sender, clock);
        return event -> Boolean.TRUE.equals(tx.execute(status -> service.handle(event)));
    }

    @Bean
    FindNotificationsQuery findNotifications(ProcessedEventStore processedEvents, NotificationRepository repository,
                                             NotificationSender sender, Clock clock) {
        return core(processedEvents, repository, sender, clock)::latestFor;   // a lambda, so only this port is exposed
    }
}
