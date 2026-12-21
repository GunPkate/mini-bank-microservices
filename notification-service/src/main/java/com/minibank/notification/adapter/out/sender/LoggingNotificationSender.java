package com.minibank.notification.adapter.out.sender;

import com.minibank.notification.application.port.out.NotificationSender;
import com.minibank.notification.domain.Notification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Stand-in for a push/SMS provider. Swap this adapter; nothing else changes (that is the point of the port). */
@Component
public class LoggingNotificationSender implements NotificationSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingNotificationSender.class);

    @Override
    public void send(Notification n) {
        log.info("NOTIFY account {} [{}]: {}", n.accountNo(), n.type(), n.message());
    }
}
