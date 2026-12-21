package com.minibank.notification.application.port.in;

import com.minibank.notification.domain.Notification;

import java.util.List;

/** Driving port: called by the web adapter. */
public interface FindNotificationsQuery {

    List<Notification> latestFor(String accountNo, int limit);
}
