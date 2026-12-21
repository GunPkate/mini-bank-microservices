package com.minibank.transfer.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Clock;
import java.util.List;

/**
 * Publishes outbox rows to the broker. Delivery is at-least-once: if the broker acknowledges but the
 * commit that marks the row published fails, the row is sent again. Consumers deduplicate by eventId.
 *
 * Order per transfer is kept: rows are taken oldest first and a batch stops at the first failure,
 * so a later event is never published before an earlier one that failed.
 */
@Component
@ConditionalOnProperty(name = "outbox.relay.enabled", havingValue = "true", matchIfMissing = true)
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxRepository repository;
    private final EventPublisher publisher;
    private final TransactionOperations tx;
    private final Clock clock;
    private final int batchSize;

    public OutboxRelay(OutboxRepository repository, EventPublisher publisher, TransactionOperations tx,
                       Clock clock, @Value("${outbox.relay.batch-size:100}") int batchSize) {
        this.repository = repository;
        this.publisher = publisher;
        this.tx = tx;
        this.clock = clock;
        this.batchSize = batchSize;
    }

    @Scheduled(fixedDelayString = "${outbox.relay.fixed-delay-ms:1000}")
    public void publishPending() {
        // Keep going while batches are full and fully published; stop on an empty batch or an error
        while (Boolean.TRUE.equals(tx.execute(status -> publishBatch()))) {
            // next batch
        }
    }

    /** @return true if the whole batch was published and there may be more rows waiting */
    boolean publishBatch() {
        List<OutboxEvent> batch = repository.lockNextUnpublished(batchSize);
        for (OutboxEvent event : batch) {
            try {
                publisher.publish(event);
                event.markPublished(clock);
            } catch (Exception e) {
                event.markAttemptFailed(e.toString());
                log.warn("Publishing outbox event {} ({} for {}) failed, attempt {}; will retry",
                        event.getId(), event.getEventType(), event.getAggregateId(), event.getAttempts(), e);
                return false;   // keep order: do not publish later events past a failed one
            }
        }
        // rows are managed entities: their changes are flushed when the transaction commits
        return batch.size() == batchSize;
    }
}
