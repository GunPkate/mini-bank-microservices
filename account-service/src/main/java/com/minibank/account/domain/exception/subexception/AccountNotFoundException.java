package com.minibank.account.domain.exception.subexception;

import com.minibank.account.domain.exception.DomainException;

import static com.minibank.account.domain.constant.ExceptionCodeConstant.CODE_ACCOUNT_NOT_FOUND;
import static com.minibank.account.domain.constant.ExceptionMessageConstant.ACCOUNT_NOT_FOUND;

public class AccountNotFoundException extends DomainException {
    public AccountNotFoundException(String accNo) {
        super(CODE_ACCOUNT_NOT_FOUND, ACCOUNT_NOT_FOUND + accNo);
    }
}
