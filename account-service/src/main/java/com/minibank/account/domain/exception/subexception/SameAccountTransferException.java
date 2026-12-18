package com.minibank.account.domain.exception.subexception;

import com.minibank.account.domain.exception.DomainException;

import static com.minibank.account.domain.constant.ExceptionCodeConstant.CODE_SAME_ACCOUNT;
import static com.minibank.account.domain.constant.ExceptionMessageConstant.SAME_ACCOUNT;

public class SameAccountTransferException extends DomainException {
    public SameAccountTransferException(String accNo) {
        super(CODE_SAME_ACCOUNT,SAME_ACCOUNT  + accNo);
    }
}
