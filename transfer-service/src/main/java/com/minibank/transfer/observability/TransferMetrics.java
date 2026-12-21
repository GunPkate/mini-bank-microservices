package com.minibank.transfer.observability;

import com.minibank.transfer.domain.Transfer;
import com.minibank.transfer.domain.TransferStatus;
import com.minibank.transfer.outbox.OutboxRepository;
import com.minibank.transfer.repo.TransferRepository;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

/**
 * Business metrics (Prometheus names in brackets):
 *  - minibank.transfers{status, failure_code}   [minibank_transfers_total]       outcome of every new transfer
 *  - minibank.transfers.unknown                 [minibank_transfers_unknown]     UNKNOWN transfers waiting for reconciliation
 *  - minibank.outbox.pending                    [minibank_outbox_pending]        events not yet on Kafka
 *  - minibank.circuitbreaker.state              [minibank_circuitbreaker_state]  0 closed, 1 open, 2 half-open
 * All tag values come from small fixed sets (status, failure codes): no account numbers, no ids (cardinality).
 */
@Component
public class TransferMetrics {

    private final MeterRegistry registry;

    public TransferMetrics(MeterRegistry registry, CircuitBreaker accountServiceCircuitBreaker,
                           OutboxRepository outbox, TransferRepository transfers) {
        this.registry = registry;
        Gauge.builder("minibank.transfers.unknown", transfers, r -> r.countByStatus(TransferStatus.UNKNOWN))
                .description("Transfers whose outcome is not known yet").register(registry);
        Gauge.builder("minibank.outbox.pending", outbox, OutboxRepository::countByPublishedAtIsNull)
                .description("Outbox events not yet published").register(registry);
        Gauge.builder("minibank.circuitbreaker.state", accountServiceCircuitBreaker, TransferMetrics::stateValue)
                .tag("name", "accountService")
                .description("0 closed, 1 open, 2 half-open").register(registry);
    }

    public void outcome(Transfer transfer) {
        Counter.builder("minibank.transfers")
                .tag("status", transfer.getStatus().name())
                .tag("failure_code", transfer.getFailureCode() == null ? "none" : transfer.getFailureCode())
                .register(registry)
                .increment();
    }

    /** [minibank_reconciliation_total{result}]: resolved_completed, resolved_failed, still_unknown, skipped */
    public void reconciliation(String result) {
        Counter.builder("minibank.reconciliation").tag("result", result).register(registry).increment();
    }

    static double stateValue(CircuitBreaker cb) {
        switch (cb.getState()) {
            case CLOSED:    return 0;
            case OPEN:      return 1;
            case HALF_OPEN: return 2;
            default:        return 3;   // disabled / forced
        }
    }
}
