package com.minibank.account.domain;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;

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

    protected Account() {}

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
