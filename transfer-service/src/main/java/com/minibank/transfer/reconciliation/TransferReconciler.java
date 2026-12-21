package com.minibank.transfer.reconciliation;

import com.minibank.transfer.client.AccountClient;
import com.minibank.transfer.client.AccountTransferResult;
import com.minibank.transfer.domain.Transfer;
import com.minibank.transfer.domain.TransferStatus;
import com.minibank.transfer.observability.CorrelationId;
import com.minibank.transfer.observability.TransferMetrics;
import com.minibank.transfer.outbox.OutboxWriter;
import com.minibank.transfer.repo.TransferRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Resolves UNKNOWN transfers (the fix of INC-001). It re-sends the SAME request with the SAME reference:
 * account-service applies a reference at most once, so the retry either finds the earlier posting
 * ("completed") or performs the transfer now; it can never move the money twice.
 *
 * Only definitive answers change the status. "Could not ask" (circuit open, unreachable, no token) or
 * another timeout leaves it UNKNOWN for the next run. Several instances may run this: @Version makes the
 * second one's update fail instead of writing a duplicate transition and event.
 */
@Component
@ConditionalOnProperty(name = "reconciliation.enabled", havingValue = "true", matchIfMissing = true)
public class TransferReconciler {

    private static final Logger log = LoggerFactory.getLogger(TransferReconciler.class);

    private final TransferRepository repository;
    private final AccountClient accountClient;
    private final OutboxWriter outboxWriter;
    private final TransactionOperations tx;
    private final TransferMetrics metrics;
    private final Clock clock;
    private final Duration minAge;

    public TransferReconciler(TransferRepository repository, AccountClient accountClient, OutboxWriter outboxWriter,
                              TransactionOperations tx, TransferMetrics metrics, Clock clock,
                              @Value("${reconciliation.min-age:PT30S}") Duration minAge) {
        this.repository = repository;
        this.accountClient = accountClient;
        this.outboxWriter = outboxWriter;
        this.tx = tx;
        this.metrics = metrics;
        this.clock = clock;
        this.minAge = minAge;
    }

    @Scheduled(fixedDelayString = "${reconciliation.fixed-delay-ms:30000}")
    public void reconcileUnknown() {
        // min-age: never race the original request that may still be in flight
        List<Transfer> stuck = repository.findTop50ByStatusAndUpdatedAtBeforeOrderByUpdatedAtAsc(
                TransferStatus.UNKNOWN, Instant.now(clock).minus(minAge));
        for (Transfer transfer : stuck) {
            MDC.put(CorrelationId.MDC_KEY, "reconcile-" + transfer.getId());
            try {
                metrics.reconciliation(reconcile(transfer));
            } finally {
                MDC.remove(CorrelationId.MDC_KEY);
            }
        }
    }

    /** @return the metric label of what happened */
    String reconcile(Transfer transfer) {
        AccountTransferResult answer = accountClient.transfer(
                transfer.getId(), transfer.getFromAccount(), transfer.getToAccount(), transfer.getAmount());
        if (!answer.isDefinitive()) {
            log.info("Transfer {} still UNKNOWN ({}), retrying later", transfer.getId(), answer.getCode());
            return "still_unknown";
        }
        if (answer.getOutcome() == AccountTransferResult.Outcome.COMPLETED) {
            transfer.markCompleted(clock);
        } else {
            transfer.markFailed(answer.getCode(), clock);
        }
        try {
            tx.executeWithoutResult(status -> {
                Transfer saved = repository.save(transfer);          // UPDATE ... WHERE version = ?
                outboxWriter.transferStatusChanged(saved);           // TransferCompleted / TransferFailed event
            });
        } catch (ObjectOptimisticLockingFailureException alreadyDone) {
            log.info("Transfer {} was resolved by another instance", transfer.getId());
            return "skipped";
        }
        log.warn("Reconciled transfer {}: UNKNOWN -> {}", transfer.getId(), transfer.getStatus());
        return transfer.getStatus() == TransferStatus.COMPLETED ? "resolved_completed" : "resolved_failed";
    }
}
