package com.minibank.account.domain.exception.subexception;

import com.minibank.account.domain.exception.DomainException;

import static com.minibank.account.domain.constant.ExceptionCodeConstant.CODE_INVALID_AMOUNT;
import static com.minibank.account.domain.constant.ExceptionMessageConstant.INVALID_AMOUNT;

public class InvalidAmountException extends DomainException {
    public InvalidAmountException(String detail) {
        super(CODE_INVALID_AMOUNT, INVALID_AMOUNT + detail);
    }
}
