package com.minibank.transfer.outbox;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

class OutboxRelayTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-21T01:00:00Z"), ZoneOffset.UTC);
    private final OutboxRepository repository = mock(OutboxRepository.class);
    private final FakePublisher publisher = new FakePublisher();
    private final OutboxRelay relay =
            new OutboxRelay(repository, publisher, TransactionOperations.withoutTransaction(), clock, 3);

    private OutboxEvent event(String transferId) {
        return OutboxEvent.create(UUID.randomUUID(), "Transfer", transferId, "TransferCompleted", "{}", clock);
    }

    @Test
    void publishesPendingEventsAndMarksThemPublished() {
        OutboxEvent a = event("t1");
        OutboxEvent b = event("t2");
        given(repository.lockNextUnpublished(3)).willReturn(List.of(a, b));

        relay.publishPending();

        assertThat(publisher.sent).containsExactly(a, b);
        assertThat(a.isPublished()).isTrue();
        assertThat(b.getPublishedAt()).isEqualTo(clock.instant());
    }

    @Test
    void stopsAtFirstFailureSoLaterEventsAreNotPublishedOutOfOrder() {
        OutboxEvent first = event("t1");
        OutboxEvent second = event("t1");
        publisher.failOn = first;
        given(repository.lockNextUnpublished(3)).willReturn(List.of(first, second));

        relay.publishPending();

        assertThat(publisher.sent).isEmpty();
        assertThat(first.isPublished()).isFalse();
        assertThat(first.getAttempts()).isEqualTo(1);
        assertThat(first.getLastError()).contains("broker down");
        assertThat(second.getAttempts()).isZero();     // not even tried
    }

    @Test
    void fullBatchTriggersAnotherBatchUntilEmpty() {
        given(repository.lockNextUnpublished(anyInt()))
                .willReturn(List.of(event("t1"), event("t2"), event("t3")))   // full: there may be more
                .willReturn(List.of(event("t4")))                             // partial: done
                .willReturn(List.of());

        relay.publishPending();

        assertThat(publisher.sent).hasSize(4);
    }

    @Test
    void longErrorMessageIsTruncatedToFitTheColumn() {
        OutboxEvent e = event("t1");
        e.markAttemptFailed("x".repeat(2000));
        assertThat(e.getLastError()).hasSize(500);
    }

    static class FakePublisher implements EventPublisher {
        final List<OutboxEvent> sent = new ArrayList<>();
        OutboxEvent failOn;

        @Override
        public void publish(OutboxEvent event) {
            if (event == failOn) {
                throw new IllegalStateException("broker down");
            }
            sent.add(event);
        }
    }
}
