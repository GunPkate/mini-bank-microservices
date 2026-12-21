package com.minibank.notification.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class NotificationPolicyTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-21T02:00:00Z"), ZoneOffset.UTC);
    private final NotificationPolicy policy = new NotificationPolicy(clock);

    static TransferEvent event(String type, String failureCode) {
        return new TransferEvent(UUID.randomUUID(), type, UUID.randomUUID(), "1000000008", "1000000016",
                new BigDecimal("300.00"), "X", failureCode, Instant.parse("2026-12-21T01:00:00Z"));
    }

    @Test
    void completedTransferNotifiesSenderAndReceiver() {
        List<Notification> result = policy.notificationsFor(event("TransferCompleted", null));

        assertThat(result).extracting(Notification::accountNo, Notification::type).containsExactly(
                org.assertj.core.groups.Tuple.tuple("1000000008", NotificationType.DEBIT),
                org.assertj.core.groups.Tuple.tuple("1000000016", NotificationType.CREDIT));
        assertThat(result.get(0).message()).isEqualTo("Transferred 300.00 THB to account xxxxxx0016");
        assertThat(result.get(1).message()).isEqualTo("Received 300.00 THB from account xxxxxx0008");
        assertThat(result.get(0).createdAt()).isEqualTo(clock.instant());
    }

    @Test
    void failedTransferNotifiesOnlySenderWithReadableReason() {
        List<Notification> result = policy.notificationsFor(event("TransferFailed", "INSUFFICIENT_FUNDS"));

        assertThat(result).singleElement().satisfies(n -> {
            assertThat(n.accountNo()).isEqualTo("1000000008");
            assertThat(n.type()).isEqualTo(NotificationType.TRANSFER_FAILED);
            assertThat(n.message()).contains("failed (insufficient funds)", "No money was moved");
        });
    }

    @Test
    void unknownOutcomeTellsSenderItIsBeingProcessed() {
        assertThat(policy.notificationsFor(event("TransferUnknown", null)))
                .singleElement()
                .extracting(Notification::type).isEqualTo(NotificationType.TRANSFER_PENDING);
    }

    @Test
    void unknownEventTypeIsIgnored() {
        assertThat(policy.notificationsFor(event("TransferReversed", null))).isEmpty();
    }

    @Test
    void messagesNeverContainTheFullAccountNumber() {
        assertThat(NotificationPolicy.mask("1000000016")).isEqualTo("xxxxxx0016");
    }
}
