package com.minibank.account.domain.exception.subexception;

import com.minibank.account.domain.exception.DomainException;

import static com.minibank.account.domain.constant.ExceptionCodeConstant.CODE_INSUFFICIENT_FUNDS;
import static com.minibank.account.domain.constant.ExceptionMessageConstant.INSUFFICIENT_FUNDS;

public class InsufficientFundsException extends DomainException {
    public InsufficientFundsException(String accNo) {
        super(CODE_INSUFFICIENT_FUNDS, INSUFFICIENT_FUNDS + accNo);
    }
}
