package com.minibank.account.domain;

import java.math.BigDecimal;

public class Account {

    private final String number;
    private BigDecimal balance;

    public Account(String number, BigDecimal openingBalance) {
        this.number = number;
        this.balance = openingBalance;
    }

    public void debit(BigDecimal amount) {
        balance = balance.subtract(amount);
    }

    public BigDecimal getBalance() {
        return balance;
    }
}
