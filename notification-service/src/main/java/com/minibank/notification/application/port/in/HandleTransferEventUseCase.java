package com.minibank.notification.application.port.in;

import com.minibank.notification.domain.TransferEvent;

/** Driving port: called by the Kafka adapter for every event. */
public interface HandleTransferEventUseCase {

    /** @return true if the event was processed now, false if it had been processed before (duplicate delivery) */
    boolean handle(TransferEvent event);
}
