package com.minibank.account.domain.dto;

import com.minibank.account.domain.Account;
import com.minibank.account.domain.AccountStatus;

import java.math.BigDecimal;

public record AccountResponse(
        String accountNumber,
        BigDecimal balance,
        AccountStatus status
) {
    public static AccountResponse genAccResponse(Account account) {
        return new AccountResponse(
                account.getAccountNo(),
                account.getBalance(),
                account.getStatus());
    }
}