package com.minibank.notification.domain;

public enum NotificationType {
    DEBIT,              // money left the account
    CREDIT,             // money arrived
    TRANSFER_FAILED,    // nothing moved
    TRANSFER_PENDING    // outcome unknown, being reconciled
}
