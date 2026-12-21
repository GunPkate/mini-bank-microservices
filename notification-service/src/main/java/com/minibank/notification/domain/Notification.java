package com.minibank.notification.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record Notification(
        UUID id,
        UUID eventId,
        UUID transferId,
        String accountNo,
        NotificationType type,
        BigDecimal amount,
        String message,
        Instant createdAt) {
}
