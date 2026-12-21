package com.minibank.transfer.observability;

import com.minibank.transfer.domain.TransferStatus;
import com.minibank.transfer.outbox.OutboxRepository;
import com.minibank.transfer.repo.TransferRepository;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

class TransferMetricsTest {

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final CircuitBreaker cb = CircuitBreaker.ofDefaults("accountService");
    private final OutboxRepository outbox = mock(OutboxRepository.class);
    private final TransferRepository transfers = mock(TransferRepository.class);

    @Test
    void gaugesReadCurrentValuesOnEveryScrape() {
        new TransferMetrics(registry, cb, outbox, transfers);
        given(outbox.countByPublishedAtIsNull()).willReturn(7L);
        given(transfers.countByStatus(TransferStatus.UNKNOWN)).willReturn(3L);

        assertThat(registry.get("minibank.outbox.pending").gauge().value()).isEqualTo(7.0);
        assertThat(registry.get("minibank.transfers.unknown").gauge().value()).isEqualTo(3.0);
        assertThat(registry.get("minibank.circuitbreaker.state").gauge().value()).isEqualTo(0.0);

        cb.transitionToOpenState();
        assertThat(registry.get("minibank.circuitbreaker.state").gauge().value()).isEqualTo(1.0);
    }
}
