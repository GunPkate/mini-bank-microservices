package com.minibank.notification.domain;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Pure business rule: who is told what about a transfer. No Spring, no I/O, so it is trivial to unit test.
 */
public class NotificationPolicy {

    private final Clock clock;

    public NotificationPolicy(Clock clock) {
        this.clock = clock;
    }

    public List<Notification> notificationsFor(TransferEvent e) {
        String amount = e.amount().toPlainString() + " THB";
        return switch (e.eventType()) {
            case "TransferCompleted" -> List.of(
                    notify(e, e.fromAccountNo(), NotificationType.DEBIT,
                            "Transferred " + amount + " to account " + mask(e.toAccountNo())),
                    notify(e, e.toAccountNo(), NotificationType.CREDIT,
                            "Received " + amount + " from account " + mask(e.fromAccountNo())));
            case "TransferFailed" -> List.of(
                    notify(e, e.fromAccountNo(), NotificationType.TRANSFER_FAILED,
                            "Transfer of " + amount + " to account " + mask(e.toAccountNo())
                                    + " failed (" + reason(e.failureCode()) + "). No money was moved."));
            case "TransferUnknown" -> List.of(
                    notify(e, e.fromAccountNo(), NotificationType.TRANSFER_PENDING,
                            "Transfer of " + amount + " to account " + mask(e.toAccountNo())
                                    + " is being processed. We will notify you of the result."));
            default -> List.of();   // unknown event types are ignored: new producers must not break old consumers
        };
    }

    /** Only the last 4 digits appear in a message, like on a bank statement. */
    static String mask(String accountNo) {
        return accountNo.length() <= 4 ? accountNo : "xxxxxx" + accountNo.substring(accountNo.length() - 4);
    }

    private static String reason(String failureCode) {
        if (failureCode == null) {
            return "unknown reason";
        }
        return switch (failureCode) {
            case "INSUFFICIENT_FUNDS" -> "insufficient funds";
            case "ACCOUNT_FROZEN" -> "account frozen";
            case "ACCOUNT_NOT_FOUND" -> "account not found";
            case "ACCOUNT_SERVICE_UNAVAILABLE", "ACCOUNT_SERVICE_CIRCUIT_OPEN" -> "service temporarily unavailable";
            default -> failureCode;
        };
    }

    private Notification notify(TransferEvent e, String accountNo, NotificationType type, String message) {
        return new Notification(UUID.randomUUID(), e.eventId(), e.transferId(), accountNo, type, e.amount(),
                message, Instant.now(clock));
    }
}
