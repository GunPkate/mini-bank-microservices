package com.minibank.account.domain;

import com.minibank.account.domain.exception.subexception.AccountFrozenException;
import com.minibank.account.domain.exception.subexception.AccountNotFoundException;
import com.minibank.account.domain.exception.subexception.SameAccountTransferException;
import com.minibank.account.domain.helper.AccountNumberGenerator;
import org.springframework.transaction.annotation.Transactional;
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


        // Always lock the smaller account number first, so opposite transfers can't deadlock
        boolean fromFirst = fromAccNo.compareTo(toAccNo) < 0;
        Account first  = loadForUpdate(fromFirst ? fromAccNo : toAccNo);
        Account second = loadForUpdate(fromFirst ? toAccNo : fromAccNo);

        Account fromAcc = fromFirst ? first : second;
        Account toAcc   = fromFirst ? second : first;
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

    private Account loadForUpdate(String accountNo) {
        return repo.findForUpdate(accountNo)
                .orElseThrow(() -> new AccountNotFoundException(accountNo));
    }

    @Transactional
    public Account openAccount(String customerId, AccountType accountType, BigDecimal initialDeposit) {
        String accNo = accountNumberGenerator.next();
        Account newAccount = Account.open(accNo, customerId, accountType, initialDeposit);
        return repo.save(newAccount);
    }

    @Transactional(readOnly = true)
    public Account getAccount(String number) {
        return repo.findById(number).orElseThrow(()-> new AccountNotFoundException(number));
    }
}
