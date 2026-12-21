package com.minibank.notification.application.port.out;

import com.minibank.notification.domain.Notification;

/** Driven port: delivers a notification to the customer (push, SMS, email...). */
public interface NotificationSender {

    void send(Notification notification);
}
