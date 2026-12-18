package com.minibank.account.domain;

import com.minibank.account.domain.exception.subexception.AccountFrozenException;
import com.minibank.account.domain.exception.subexception.InsufficientFundsException;
import com.minibank.account.domain.exception.subexception.InvalidAmountException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;

import static com.minibank.account.domain.constant.AccountConstant.INITIAL_DEPOSIT;

@Entity
@Table(name = "account")
public class Account {

    @Id
    private String number;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balance;

    @Column
    @Enumerated(EnumType.STRING)
    private AccountStatus status;

    @Column(name = "account_type")
    @Enumerated(EnumType.STRING)
    private AccountType accountType;

    @Column(name = "customer_id")
    private String customerId;

    @Column(name = "created_at")
    private Instant createdAt;

    protected Account() {
    }

    public Account(String number, BigDecimal openingBalance) {
        this.number = number;
        this.balance = openingBalance;
        this.createdAt = Instant.now();
        this.accountType = AccountType.SAVINGS;
        status = AccountStatus.ACTIVE;
    }

    public static Account open(String number, String customerId, AccountType type, BigDecimal initialDeposit) {
        if(initialDeposit.compareTo(INITIAL_DEPOSIT) < 0){
            throw new InvalidAmountException("initial deposit must be at least 500.00");
        }
        Account newAccount = new Account(number, initialDeposit);
        newAccount.setAccountType(type);
        newAccount.setCustomerId(customerId);
        return newAccount;
    }

    public void debit(BigDecimal amount) {
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidAmountException("must be greater than zero");
        }
        if (status == AccountStatus.FROZEN) {
            throw new AccountFrozenException(number);
        }
        if (amount.compareTo(balance) > 0) {
            throw new InsufficientFundsException(number);
        }
        balance = balance.subtract(amount);
    }

    public void credit(BigDecimal amount) {
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidAmountException("must be greater than zero");
        }
        if (status.equals(AccountStatus.FROZEN)) {
            throw new AccountFrozenException(number);
        }
        balance = balance.add(amount);
    }

    public String getAccountNo() {
        return number;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public AccountStatus getStatus() {
        return status;
    }

    private void setCustomerId(String customerId) {
        this.customerId = customerId;
    }

    private void setAccountType(AccountType accountType) {
        this.accountType = accountType;
    }

    public void freezeAccount() {
        status = AccountStatus.FROZEN;
    }
}
