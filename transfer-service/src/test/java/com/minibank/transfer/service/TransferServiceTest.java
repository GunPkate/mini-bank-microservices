package com.minibank.transfer.service;

import com.minibank.transfer.domain.Transfer;
import com.minibank.transfer.exception.IdempotencyKeyReusedException;
import com.minibank.transfer.exception.RequestInProgressException;
import com.minibank.transfer.idempotency.IdempotencyStore;
import com.minibank.transfer.repo.TransferRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

class TransferServiceTest {

    private static final String KEY = "abc-123";
    private static final String FROM = "1000000008";
    private static final String TO = "1000000016";
    private static final BigDecimal AMOUNT = new BigDecimal("300.00");

    private final TransferRepository repository = mock(TransferRepository.class);
    private final IdempotencyStore idempotencyStore = mock(IdempotencyStore.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-19T01:00:00Z"), ZoneOffset.UTC);
    private final TransferService service = new TransferService(repository, idempotencyStore, clock);

    @Test
    void newKeyCreatesPendingTransfer() {
        given(repository.findByIdempotencyKey(KEY)).willReturn(Optional.empty());
        given(idempotencyStore.tryAcquire(KEY)).willReturn(true);
        given(repository.save(any(Transfer.class))).willAnswer(inv -> inv.getArgument(0));

        Transfer result = service.createTransfer(KEY, FROM, TO, AMOUNT);

        assertThat(result.getIdempotencyKey()).isEqualTo(KEY);
        then(repository).should().save(any(Transfer.class));
    }

    @Test
    void sameKeySameBodyReturnsExistingTransfer() {
        Transfer existing = Transfer.initiate(KEY, FROM, TO, AMOUNT, clock);
        given(repository.findByIdempotencyKey(KEY)).willReturn(Optional.of(existing));

        Transfer result = service.createTransfer(KEY, FROM, TO, AMOUNT);

        assertThat(result.getId()).isEqualTo(existing.getId());
        then(repository).should(never()).save(any(Transfer.class));     // no second transfer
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
}