package com.minibank.transfer.api;

import com.minibank.transfer.exception.IdempotencyKeyReusedException;
import com.minibank.transfer.exception.RequestInProgressException;
import com.minibank.transfer.exception.TransferNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import javax.validation.ConstraintViolationException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(TransferNotFoundException.class)
    ResponseEntity<ApiError> notFound(TransferNotFoundException ex) {
        return error(HttpStatus.NOT_FOUND, "TRANSFER_NOT_FOUND", ex.getMessage());
    }

    @ExceptionHandler(RequestInProgressException.class)
    ResponseEntity<ApiError> inProgress(RequestInProgressException ex) {
        return error(HttpStatus.CONFLICT, "REQUEST_IN_PROGRESS", ex.getMessage());
    }

    @ExceptionHandler(IdempotencyKeyReusedException.class)
    ResponseEntity<ApiError> keyReused(IdempotencyKeyReusedException ex) {
        return error(HttpStatus.UNPROCESSABLE_ENTITY, "IDEMPOTENCY_KEY_REUSED", ex.getMessage());
    }

    /** Transfer.initiate() rules: same account, non-positive amount. */
    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ApiError> invalidTransfer(IllegalArgumentException ex) {
        return error(HttpStatus.BAD_REQUEST, "INVALID_TRANSFER", ex.getMessage());
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    ResponseEntity<ApiError> missingHeader(MissingRequestHeaderException ex) {
        if (TransferController.IDEMPOTENCY_KEY.equalsIgnoreCase(ex.getHeaderName())) {
            return error(HttpStatus.BAD_REQUEST, "IDEMPOTENCY_KEY_REQUIRED",
                    "Header " + TransferController.IDEMPOTENCY_KEY + " is required");
        }
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> invalidBody(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
          .forEach(fe -> errors.putIfAbsent(fe.getField(), fe.getDefaultMessage()));
        return ResponseEntity.badRequest().body(new ApiError(400, HttpStatus.BAD_REQUEST.getReasonPhrase(),
                "Request validation failed", "VALIDATION_FAILED", errors));
    }

    /** @Validated header checks (blank or too long Idempotency-Key). */
    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<ApiError> invalidParameter(ConstraintViolationException ex) {
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", ex.getMessage());
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<ApiError> malformed(Exception ex) {
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Malformed request");
    }

    /** Redis is needed for idempotency: without it we refuse transfers instead of risking duplicates. */
    @ExceptionHandler(RedisConnectionFailureException.class)
    ResponseEntity<ApiError> redisDown(RedisConnectionFailureException ex) {
        log.error("Redis unavailable, refusing transfer", ex);
        return error(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE", "Please retry later");
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> unexpected(Exception ex) {
        log.error("Unexpected error", ex);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "An unexpected error occurred");
    }

    private static ResponseEntity<ApiError> error(HttpStatus status, String code, String detail) {
        return ResponseEntity.status(status)
                .body(new ApiError(status.value(), status.getReasonPhrase(), detail, code, Collections.emptyMap()));
    }
}
