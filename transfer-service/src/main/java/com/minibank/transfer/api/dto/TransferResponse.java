package com.minibank.transfer.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.minibank.transfer.domain.Transfer;
import com.minibank.transfer.domain.TransferStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)   // failureCode only appears for FAILED / UNKNOWN
public class TransferResponse {

    private final UUID id;
    private final TransferStatus status;
    private final String fromAccountNo;
    private final String toAccountNo;
    private final BigDecimal amount;
    private final String failureCode;
    private final Instant createdAt;
    private final Instant updatedAt;

    private TransferResponse(Transfer t) {
        this.id = t.getId();
        this.status = t.getStatus();
        this.fromAccountNo = t.getFromAccount();
        this.toAccountNo = t.getToAccount();
        this.amount = t.getAmount();
        this.failureCode = t.getFailureCode();
        this.createdAt = t.getCreatedAt();
        this.updatedAt = t.getUpdatedAt();
    }

    public static TransferResponse from(Transfer transfer) {
        return new TransferResponse(transfer);
    }

    public UUID getId() { return id; }
    public TransferStatus getStatus() { return status; }
    public String getFromAccountNo() { return fromAccountNo; }
    public String getToAccountNo() { return toAccountNo; }
    public BigDecimal getAmount() { return amount; }
    public String getFailureCode() { return failureCode; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
