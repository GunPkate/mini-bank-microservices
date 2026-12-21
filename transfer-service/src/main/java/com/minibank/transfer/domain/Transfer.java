package com.minibank.transfer.domain;

import com.minibank.transfer.exception.IllegalTransferStateException;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.Id;
import javax.persistence.Table;
import javax.persistence.Version;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "transfer")
public class Transfer {

    @Id
    private UUID id;

    @Column(name = "idempotency_key", nullable = false, unique = true, updatable = false)
    private String idempotencyKey;

    @Column(name = "from_account", nullable = false, updatable = false)
    private String fromAccount;

    @Column(name = "to_account", nullable = false, updatable = false)
    private String toAccount;

    @Column(nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TransferStatus status;

    @Column(name = "failure_code")
    private String failureCode;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Optimistic lock. A wrapper type, so Spring Data treats version == null as "new" (persist, no extra SELECT). */
    @Version
    private Long version;

    protected Transfer() {
        // for JPA
    }

    public static Transfer initiate(String idempotencyKey, String fromAccount, String toAccount,
                                    BigDecimal amount, Clock clock) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be greater than zero");
        }
        if (fromAccount.equals(toAccount)) {
            throw new IllegalArgumentException("Cannot transfer to the same account");
        }
        Transfer t = new Transfer();
        t.id = UUID.randomUUID();
        t.idempotencyKey = idempotencyKey;
        t.fromAccount = fromAccount;
        t.toAccount = toAccount;
        t.amount = amount;
        t.status = TransferStatus.PENDING;
        t.createdAt = Instant.now(clock);
        t.updatedAt = t.createdAt;
        return t;
    }

    public void markCompleted(Clock clock) {
        moveTo(TransferStatus.COMPLETED, clock);
    }

    public void markFailed(String failureCode, Clock clock) {
        moveTo(TransferStatus.FAILED, clock);
        this.failureCode = failureCode;
    }

    public void markUnknown(Clock clock) {
        moveTo(TransferStatus.UNKNOWN, clock);
    }

    private void moveTo(TransferStatus target, Clock clock) {
        boolean allowed =
                (status == TransferStatus.PENDING && target != TransferStatus.PENDING)
                        || (status == TransferStatus.UNKNOWN
                        && (target == TransferStatus.COMPLETED || target == TransferStatus.FAILED));
        if (!allowed) {
            throw new IllegalTransferStateException(status, target);
        }
        this.status = target;
        this.updatedAt = Instant.now(clock);
    }

    public UUID getId()                 { return id; }
    public String getIdempotencyKey()   { return idempotencyKey; }
    public String getFromAccount()      { return fromAccount; }
    public String getToAccount()        { return toAccount; }
    public BigDecimal getAmount()       { return amount; }
    public TransferStatus getStatus()   { return status; }
    public String getFailureCode()      { return failureCode; }
    public Instant getCreatedAt()       { return createdAt; }
    public Instant getUpdatedAt()       { return updatedAt; }
    public Long getVersion()            { return version; }
}