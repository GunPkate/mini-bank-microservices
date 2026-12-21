package com.minibank.notification.application.port.out;

import com.minibank.notification.domain.Notification;

import java.util.List;

/** Driven port: persistence for notifications. */
public interface NotificationRepository {

    void saveAll(List<Notification> notifications);

    List<Notification> findLatestByAccountNo(String accountNo, int limit);
}
