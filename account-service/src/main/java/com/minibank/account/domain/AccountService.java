package com.minibank.account.domain;

import com.minibank.account.domain.exception.subexception.AccountFrozenException;
import com.minibank.account.domain.exception.subexception.AccountNotFoundException;
import com.minibank.account.domain.exception.subexception.SameAccountTransferException;
import com.minibank.account.domain.helper.AccountNumberGenerator;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
public class AccountService {

    private final AccountRepo repo;
    private final AccountNumberGenerator accountNumberGenerator;
    public AccountService(AccountRepo repo, AccountNumberGenerator accountNumberGenerator) {
        this.repo = repo;
        this.accountNumberGenerator = accountNumberGenerator;
    }

    @Transactional
    public void transferInitiate(String fromAccNo, String toAccNo, BigDecimal amount){
        if (fromAccNo.equals(toAccNo)) {
            throw new SameAccountTransferException(fromAccNo);
        }
        Account fromAcc = repo.findForUpdate(fromAccNo)
                .orElseThrow(() -> new AccountNotFoundException(fromAccNo));
        Account toAcc = repo.findForUpdate(toAccNo)
                .orElseThrow(() -> new AccountNotFoundException(toAccNo));
        applyTransfer(fromAcc, toAcc, amount);
    }

    private void applyTransfer(Account fromAcc, Account toAcc, BigDecimal amount) {

        if (isNotFrozen(fromAcc) && isNotFrozen(toAcc)) {
            fromAcc.debit(amount);
            toAcc.credit(amount);
        } else if (!isNotFrozen(fromAcc)) {
            throw new AccountFrozenException(fromAcc.getAccountNo());
        } else if (!isNotFrozen(toAcc)) {
            throw new AccountFrozenException(toAcc.getAccountNo());
        }

    }

    public boolean isNotFrozen(Account account) {
        return !account.getStatus().equals(AccountStatus.FROZEN);
    }

    @Transactional
    public Account openAccount(String customerId, AccountType accountType, BigDecimal initialDeposit) {
        String accNo = accountNumberGenerator.next();
        Account newAccount = Account.open(accNo, customerId, accountType, initialDeposit);
        return repo.save(newAccount);
    }

}
