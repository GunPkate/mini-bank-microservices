package com.minibank.account.domain.exception.subexception;

import com.minibank.account.domain.exception.DomainException;

import static com.minibank.account.domain.constant.ExceptionCodeConstant.CODE_ACCOUNT_FROZEN;
import static com.minibank.account.domain.constant.ExceptionMessageConstant.ACCOUNT_FROZEN;

public class AccountFrozenException extends DomainException {
    public AccountFrozenException(String accNo) {
        super(CODE_ACCOUNT_FROZEN, ACCOUNT_FROZEN + accNo);
    }
}
