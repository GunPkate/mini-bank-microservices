package com.minibank.account.domain;

import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
public class AccountService {

    private final AccountRepo repo;

    public AccountService(AccountRepo repo) {
        this.repo = repo;
    }

    @Transactional
    public void transferInitiate(String fromAccNo, String toAccNo, BigDecimal amount){
        if (fromAccNo.equals(toAccNo)) {
            throw new IllegalArgumentException("Can not transfer to the same account");
        }
        Account fromAcc = repo.findForUpdate(fromAccNo).orElseThrow();
        Account toAcc = repo.findForUpdate(toAccNo).orElseThrow();
        applyTransfer(fromAcc, toAcc, amount);
    }

    private void applyTransfer(Account fromAcc, Account toAcc, BigDecimal amount) {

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
}
