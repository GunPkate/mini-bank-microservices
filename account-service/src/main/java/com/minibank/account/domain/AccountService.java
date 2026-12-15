package com.minibank.account.domain;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
public class AccountService {

    private final AccountRepo repo;

    public AccountService(AccountRepo repo) {
        this.repo = repo;
    }

    public void transfer(Account fromAcc, Account toAcc, BigDecimal amount) {
        if (fromAcc.getAccountNo().equals(toAcc.getAccountNo())) {
            throw new IllegalArgumentException("Can not transfer to the same account");
        }

        if (isNotFrozen(fromAcc) && isNotFrozen(toAcc)) {
            fromAcc.debit(amount);
            toAcc.credit(amount);
        } else if (!isNotFrozen(fromAcc)) {
            throw new IllegalArgumentException("Target Account is frozen");
        } else if (!isNotFrozen(toAcc)) {
            throw new IllegalArgumentException("Your Account is frozen");
        }

    }

    public boolean isNotFrozen(Account account) {
        return !account.getStatus().equals(AccountStatus.FROZEN);
    }

    public boolean accountExist(Account account){
        return !repo.findById(account.getAccountNo()).isEmpty();
    }
}
