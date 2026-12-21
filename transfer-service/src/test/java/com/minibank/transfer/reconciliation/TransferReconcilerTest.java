package com.minibank.transfer.reconciliation;

import com.minibank.transfer.client.AccountClient;
import com.minibank.transfer.client.AccountTransferResult;
import com.minibank.transfer.domain.Transfer;
import com.minibank.transfer.domain.TransferStatus;
import com.minibank.transfer.observability.TransferMetrics;
import com.minibank.transfer.outbox.OutboxRepository;
import com.minibank.transfer.outbox.OutboxWriter;
import com.minibank.transfer.repo.TransferRepository;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.support.TransactionOperations;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

class TransferReconcilerTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-21T03:00:00Z"), ZoneOffset.UTC);
    private final TransferRepository repository = mock(TransferRepository.class);
    private final AccountClient accountClient = mock(AccountClient.class);
    private final OutboxWriter outboxWriter = mock(OutboxWriter.class);
    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private final TransferReconciler reconciler = new TransferReconciler(repository, accountClient, outboxWriter,
            TransactionOperations.withoutTransaction(),
            new TransferMetrics(meters, CircuitBreaker.ofDefaults("t"), mock(OutboxRepository.class), repository),
            clock, Duration.ofSeconds(30));

    private Transfer unknownTransfer() {
        Transfer t = Transfer.initiate("key-1", "1000000008", "1000000016", new BigDecimal("300.00"), clock);
        t.markUnknown(clock);
        return t;
    }

    private void accountServiceAnswers(Transfer t, AccountTransferResult answer) {
        given(accountClient.transfer(eq(t.getId()), eq("1000000008"), eq("1000000016"), any())).willReturn(answer);
    }

    @Test
    void retryWithSameReferenceThatSucceedsCompletesTheTransfer() {
        Transfer t = unknownTransfer();
        accountServiceAnswers(t, AccountTransferResult.completed());   // posted earlier, or posted now: same answer
        given(repository.save(t)).willReturn(t);

        assertThat(reconciler.reconcile(t)).isEqualTo("resolved_completed");

        assertThat(t.getStatus()).isEqualTo(TransferStatus.COMPLETED);
        then(outboxWriter).should().transferStatusChanged(t);           // TransferCompleted event for consumers
    }

    @Test
    void businessRefusalFailsTheTransfer() {
        Transfer t = unknownTransfer();
        accountServiceAnswers(t, AccountTransferResult.rejected("INSUFFICIENT_FUNDS"));
        given(repository.save(t)).willReturn(t);

        assertThat(reconciler.reconcile(t)).isEqualTo("resolved_failed");
        assertThat(t.getFailureCode()).isEqualTo("INSUFFICIENT_FUNDS");
    }

    @Test
    void couldNotAskLeavesItUnknown() {
        Transfer t = unknownTransfer();
        accountServiceAnswers(t, AccountTransferResult.rejected(AccountClient.CIRCUIT_OPEN));

        assertThat(reconciler.reconcile(t)).isEqualTo("still_unknown");

        assertThat(t.getStatus()).isEqualTo(TransferStatus.UNKNOWN);    // NOT failed: the money may have moved
        then(repository).should(never()).save(any());
    }

    @Test
    void anotherInstanceWinsTheOptimisticLock() {
        Transfer t = unknownTransfer();
        accountServiceAnswers(t, AccountTransferResult.completed());
        given(repository.save(t)).willThrow(new ObjectOptimisticLockingFailureException(Transfer.class, t.getId()));

        assertThat(reconciler.reconcile(t)).isEqualTo("skipped");
    }

    @Test
    void onlyTransfersOlderThanMinAgeAreTouchedAndResultsAreCounted() {
        Transfer t = unknownTransfer();
        given(repository.findTop50ByStatusAndUpdatedAtBeforeOrderByUpdatedAtAsc(
                TransferStatus.UNKNOWN, Instant.parse("2026-12-21T02:59:30Z"))).willReturn(List.of(t));
        accountServiceAnswers(t, AccountTransferResult.unknown("ACCOUNT_SERVICE_TIMEOUT"));

        reconciler.reconcileUnknown();

        assertThat(meters.get("minibank.reconciliation").tag("result", "still_unknown").counter().count()).isEqualTo(1.0);
    }
}
