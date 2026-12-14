package com.minibank.account.domain;

import java.math.BigDecimal;

public class Account {

    private final String number;
    private BigDecimal balance;
    private AccountStatus status;

    public Account(String number, BigDecimal openingBalance) {
        this.number = number;
        this.balance = openingBalance;
        status = AccountStatus.ACTIVE;
    }

    public void debit(BigDecimal amount) {
        if(amount.compareTo(balance) > 0){
            throw new IllegalArgumentException("Amount exceed existing balance");
        }
        if( amount.compareTo(BigDecimal.ZERO) <= 0 ){
            throw new IllegalArgumentException("Amount is Zero or Negative");
        }
        if( status.equals(AccountStatus.FROZEN)){
            throw new IllegalArgumentException("Account is frozen");
        }
        balance = balance.subtract(amount);
    }

    public void credit(BigDecimal amount) {
        if( amount.compareTo(BigDecimal.ZERO) <= 0 ){
            throw new IllegalArgumentException("Amount is Zero or Negative");
        }
        if( status.equals(AccountStatus.FROZEN)){
            throw new IllegalArgumentException("Account is frozen");
        }
        balance = balance.add(amount);
    }

    public String getAccountNo() {
        return number;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public AccountStatus getStatus(){
        return status;
    }

    public void freezeAccount(){ status = AccountStatus.FROZEN; }
}
