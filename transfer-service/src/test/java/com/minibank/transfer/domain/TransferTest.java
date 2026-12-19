package com.minibank.transfer.domain;

import com.minibank.transfer.exception.IllegalTransferStateException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TransferTest {

    private static final Instant NOW = Instant.parse("2026-12-19T01:00:00Z");
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    private Transfer newTransfer() {
        return Transfer.initiate("key-001", "1000000008", "1000000016", new BigDecimal("300.00"), clock);
    }

    @Test
    void initiateCreatesPendingTransfer() {
        Transfer t = newTransfer();

        assertThat(t.getId()).isNotNull();
        assertThat(t.getStatus()).isEqualTo(TransferStatus.PENDING);
        assertThat(t.getAmount()).isEqualByComparingTo("300.00");
        assertThat(t.getCreatedAt()).isEqualTo(NOW);
    }

    @Test
    void initiateRejectsZeroOrNegativeAmount() {
        assertThatThrownBy(() ->
                Transfer.initiate("key-001", "1000000008", "1000000016", BigDecimal.ZERO, clock))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void initiateRejectsSameAccount() {
        assertThatThrownBy(() ->
                Transfer.initiate("key-001", "1000000008", "1000000008", new BigDecimal("1.00"), clock))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void pendingCanComplete() {
        Transfer t = newTransfer();
        t.markCompleted(clock);
        assertThat(t.getStatus()).isEqualTo(TransferStatus.COMPLETED);
    }

    @Test
    void pendingCanFailWithCode() {
        Transfer t = newTransfer();
        t.markFailed("INSUFFICIENT_FUNDS", clock);
        assertThat(t.getStatus()).isEqualTo(TransferStatus.FAILED);
        assertThat(t.getFailureCode()).isEqualTo("INSUFFICIENT_FUNDS");
    }

    @Test
    void unknownCanBeResolvedToCompleted() {
        Transfer t = newTransfer();
        t.markUnknown(clock);
        t.markCompleted(clock);
        assertThat(t.getStatus()).isEqualTo(TransferStatus.COMPLETED);
    }

    @Test
    void completedTransferCannotFail() {
        Transfer t = newTransfer();
        t.markCompleted(clock);
        assertThatThrownBy(() -> t.markFailed("ANY", clock))
                .isInstanceOf(IllegalTransferStateException.class);
    }
}