package com.minibank.transfer.service;

import com.minibank.transfer.client.AccountClient;
import com.minibank.transfer.client.AccountTransferResult;
import com.minibank.transfer.domain.Transfer;
import com.minibank.transfer.domain.TransferStatus;
import com.minibank.transfer.exception.IdempotencyKeyReusedException;
import com.minibank.transfer.exception.RequestInProgressException;
import com.minibank.transfer.exception.TransferNotFoundException;
import com.minibank.transfer.idempotency.IdempotencyStore;
import com.minibank.transfer.observability.TransferMetrics;
import com.minibank.transfer.outbox.OutboxRepository;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import com.minibank.transfer.outbox.OutboxWriter;
import com.minibank.transfer.repo.TransferRepository;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;

class TransferServiceTest {

    private static final String KEY = "abc-123";
    private static final String FROM = "1000000008";
    private static final String TO = "1000000016";
    private static final BigDecimal AMOUNT = new BigDecimal("300.00");

    private final TransferRepository repository = mock(TransferRepository.class);
    private final IdempotencyStore idempotencyStore = mock(IdempotencyStore.class);
    private final AccountClient accountClient = mock(AccountClient.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-19T01:00:00Z"), ZoneOffset.UTC);
    private final OutboxWriter outboxWriter = mock(OutboxWriter.class);
    // withoutTransaction(): runs the callback directly, so the unit test needs no transaction manager
    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private final TransferMetrics metrics = new TransferMetrics(meters, CircuitBreaker.ofDefaults("test"),
            mock(OutboxRepository.class), repository);
    private final TransferService service = new TransferService(repository, idempotencyStore, accountClient,
            outboxWriter, TransactionOperations.withoutTransaction(), metrics, clock);

    /** New key, key acquired, save returns what it is given, and account-service answers with the given result. */
    private void newTransferWith(AccountTransferResult accountServiceAnswer) {
        given(repository.findByIdempotencyKey(KEY)).willReturn(Optional.empty());
        given(idempotencyStore.tryAcquire(KEY)).willReturn(true);
        given(repository.save(any(Transfer.class))).willAnswer(inv -> inv.getArgument(0));
        given(accountClient.transfer(any(), eq(FROM), eq(TO), eq(AMOUNT))).willReturn(accountServiceAnswer);
    }

    @Test
    void newKeyCallsAccountServiceAndCompletes() {
        newTransferWith(AccountTransferResult.completed());

        Transfer result = service.createTransfer(KEY, FROM, TO, AMOUNT);

        assertThat(result.getIdempotencyKey()).isEqualTo(KEY);
        assertThat(result.getStatus()).isEqualTo(TransferStatus.COMPLETED);
        then(accountClient).should().transfer(any(), eq(FROM), eq(TO), eq(AMOUNT));
    }

    @Test
    void rejectedByAccountServiceMarksFailedWithCode() {
        newTransferWith(AccountTransferResult.rejected("INSUFFICIENT_FUNDS"));

        Transfer result = service.createTransfer(KEY, FROM, TO, AMOUNT);

        assertThat(result.getStatus()).isEqualTo(TransferStatus.FAILED);
        assertThat(result.getFailureCode()).isEqualTo("INSUFFICIENT_FUNDS");
    }

    @Test
    void noReliableAnswerMarksUnknownAndKeepsTheKey() {
        newTransferWith(AccountTransferResult.unknown("ACCOUNT_SERVICE_TIMEOUT"));

        Transfer result = service.createTransfer(KEY, FROM, TO, AMOUNT);

        assertThat(result.getStatus()).isEqualTo(TransferStatus.UNKNOWN);
        then(idempotencyStore).should(never()).release(anyString());   // a retry must not move money twice
    }

    @Test
    void failedInitialSaveReleasesKeyAndSkipsAccountService() {
        given(repository.findByIdempotencyKey(KEY)).willReturn(Optional.empty());
        given(idempotencyStore.tryAcquire(KEY)).willReturn(true);
        willThrow(new IllegalStateException("database down")).given(repository).save(any(Transfer.class));

        assertThatThrownBy(() -> service.createTransfer(KEY, FROM, TO, AMOUNT))
                .isInstanceOf(IllegalStateException.class);
        then(idempotencyStore).should().release(KEY);
        then(accountClient).shouldHaveNoInteractions();
    }

    @Test
    void sameKeySameBodyReturnsExistingTransfer() {
        Transfer existing = Transfer.initiate(KEY, FROM, TO, AMOUNT, clock);
        given(repository.findByIdempotencyKey(KEY)).willReturn(Optional.of(existing));

        Transfer result = service.createTransfer(KEY, FROM, TO, AMOUNT);

        assertThat(result.getId()).isEqualTo(existing.getId());
        then(repository).should(never()).save(any(Transfer.class));     // no second transfer
        then(accountClient).shouldHaveNoInteractions();                  // and no second money movement
    }

    @Test
    void sameKeyDifferentBodyIsRejected() {
        Transfer existing = Transfer.initiate(KEY, FROM, TO, AMOUNT, clock);
        given(repository.findByIdempotencyKey(KEY)).willReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.createTransfer(KEY, FROM, TO, new BigDecimal("999.00")))
                .isInstanceOf(IdempotencyKeyReusedException.class);
    }

    @Test
    void keyHeldByAnotherRequestIsRejected() {
        given(repository.findByIdempotencyKey(KEY)).willReturn(Optional.empty());
        given(idempotencyStore.tryAcquire(KEY)).willReturn(false);

        assertThatThrownBy(() -> service.createTransfer(KEY, FROM, TO, AMOUNT))
                .isInstanceOf(RequestInProgressException.class);
        then(repository).should(never()).save(any(Transfer.class));
    }

    @Test
    void unknownTransferIdIsNotFound() {
        UUID id = UUID.randomUUID();
        given(repository.findById(id)).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.getTransfer(id)).isInstanceOf(TransferNotFoundException.class);
    }

    @Test
    void outcomeIsRecordedWithExactlyOneOutboxEvent() {
        newTransferWith(AccountTransferResult.completed());

        Transfer result = service.createTransfer(KEY, FROM, TO, AMOUNT);

        then(outboxWriter).should().transferStatusChanged(result);   // saved in the same transaction
    }

    @Test
    void outcomeIsCountedByStatusAndFailureCode() {
        newTransferWith(AccountTransferResult.rejected("INSUFFICIENT_FUNDS"));

        service.createTransfer(KEY, FROM, TO, AMOUNT);

        assertThat(meters.get("minibank.transfers").tag("status", "FAILED")
                .tag("failure_code", "INSUFFICIENT_FUNDS").counter().count()).isEqualTo(1.0);
    }

    @Test
    void retryWithSameKeyPublishesNoSecondEvent() {
        Transfer existing = Transfer.initiate(KEY, FROM, TO, AMOUNT, clock);
        given(repository.findByIdempotencyKey(KEY)).willReturn(Optional.of(existing));

        service.createTransfer(KEY, FROM, TO, AMOUNT);

        then(outboxWriter).shouldHaveNoInteractions();
    }
}
