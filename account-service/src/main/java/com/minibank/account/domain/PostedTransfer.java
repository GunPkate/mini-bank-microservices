package com.minibank.account.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Proof that the transfer with this reference has been applied to the balances. */
@Entity
@Table(name = "posted_transfer")
public class PostedTransfer {

    @Id
    private UUID reference;

    @Column(name = "from_account", nullable = false)
    private String fromAccount;

    @Column(name = "to_account", nullable = false)
    private String toAccount;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "posted_at", nullable = false)
    private Instant postedAt;

    protected PostedTransfer() {
        // for JPA
    }

    public PostedTransfer(UUID reference, String fromAccount, String toAccount, BigDecimal amount, Instant postedAt) {
        this.reference = reference;
        this.fromAccount = fromAccount;
        this.toAccount = toAccount;
        this.amount = amount;
        this.postedAt = postedAt;
    }

    /** Same transfer, or a different request that reuses the reference by mistake? */
    public boolean sameAs(String from, String to, BigDecimal otherAmount) {
        return fromAccount.equals(from) && toAccount.equals(to) && amount.compareTo(otherAmount) == 0;
    }

    public UUID getReference() { return reference; }
}
