package com.minibank.account.domain.exception;

import com.minibank.account.domain.exception.subexception.TransferReferenceConflictException;
import com.minibank.account.domain.exception.subexception.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import java.util.Map;
import java.util.stream.Collectors;

import static com.minibank.account.domain.constant.ExceptionCodeConstant.*;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private ProblemDetail problem(HttpStatus status, String code, String detail) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setProperty("code", code);
        return pd;
    }

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // 404: the resource doesn't exist
    @ExceptionHandler(AccountNotFoundException.class)
    public ProblemDetail handleNotFound(AccountNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, CODE_ACCOUNT_NOT_FOUND, ex.getMessage());
    }

    // 422: a valid request that the business rules refuse
    @ExceptionHandler(TransferReferenceConflictException.class)
    public ProblemDetail handleReferenceConflict(TransferReferenceConflictException ex) {
        return problem(HttpStatus.CONFLICT, ex.getCode(), ex.getMessage());
    }

    @ExceptionHandler(InsufficientFundsException.class)
    public ProblemDetail handleInsufficientFunds(InsufficientFundsException ex) {
        return problem(HttpStatus.UNPROCESSABLE_CONTENT, CODE_INSUFFICIENT_FUNDS, ex.getMessage());
    }

    // 409: conflicts with the account's current state
    @ExceptionHandler(AccountFrozenException.class)
    public ProblemDetail handleFrozen(AccountFrozenException ex) {
        return problem(HttpStatus.CONFLICT, CODE_ACCOUNT_FROZEN, ex.getMessage());
    }

    // 400: bad input that passed format validation
    @ExceptionHandler({InvalidAmountException.class, SameAccountTransferException.class})
    public ProblemDetail handleBadRequest(DomainException ex) {
        return problem(HttpStatus.BAD_REQUEST, ex.getCode(), ex.getMessage());
    }

    // 400: @Valid failed; list every bad field
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> errors = ex.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.toMap(
                        fe -> fe.getField(),
                        fe -> fe.getDefaultMessage() == null ? "invalid" : fe.getDefaultMessage(),
                        (first, second) -> first));
        ProblemDetail pd = problem(HttpStatus.BAD_REQUEST, CODE_VALIDATION_FAILED, "Request validation failed");
        pd.setProperty("errors", errors);
        return pd;
    }

    // 500: anything unexpected. Log the details, show the client nothing internal
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex) {
        log.error("Unexpected error", ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "An unexpected error occurred");
    }
}
