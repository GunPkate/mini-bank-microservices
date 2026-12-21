package com.minibank.transfer.outbox;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * The JSON body of a transfer event (contract: docs/events/transfer-events.md).
 * Amount and time are strings on purpose: no floating point, no date-format surprises across languages.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class TransferEventPayload {

    public static final int SCHEMA_VERSION = 1;

    public final int schemaVersion = SCHEMA_VERSION;
    public final String eventId;
    public final String eventType;
    public final String transferId;
    public final String fromAccountNo;
    public final String toAccountNo;
    public final String amount;
    public final String status;
    public final String failureCode;
    public final String occurredAt;

    public TransferEventPayload(String eventId, String eventType, String transferId, String fromAccountNo,
                                String toAccountNo, String amount, String status, String failureCode,
                                String occurredAt) {
        this.eventId = eventId;
        this.eventType = eventType;
        this.transferId = transferId;
        this.fromAccountNo = fromAccountNo;
        this.toAccountNo = toAccountNo;
        this.amount = amount;
        this.status = status;
        this.failureCode = failureCode;
        this.occurredAt = occurredAt;
    }
}
