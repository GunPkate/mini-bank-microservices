package com.minibank.account.domain.exception;

import com.minibank.account.domain.exception.subexception.AccountNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import static com.minibank.account.domain.constant.ExceptionCodeConstant.CODE_ACCOUNT_NOT_FOUND;

@RestControllerAdvice
public class GlobalException {
    private ProblemDetail problem(HttpStatus status, String code, String detail) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setProperty("code", code);
        return pd;
    }

    private static final Logger log = LoggerFactory.getLogger(GlobalException.class);

    @ExceptionHandler()
    public ProblemDetail handleAccountNotFound(AccountNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, CODE_ACCOUNT_NOT_FOUND, ex.getMessage());
    }

}
