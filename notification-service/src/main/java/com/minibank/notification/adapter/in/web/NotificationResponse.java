package com.minibank.notification.adapter.in.web;

import com.minibank.notification.domain.Notification;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record NotificationResponse(UUID id, UUID transferId, String type, BigDecimal amount,
                                   String message, Instant createdAt) {

    static NotificationResponse from(Notification n) {
        return new NotificationResponse(n.id(), n.transferId(), n.type().name(), n.amount(), n.message(), n.createdAt());
    }
}
