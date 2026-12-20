package com.minibank.transfer.exception;

public class RequestInProgressException extends RuntimeException {
    public RequestInProgressException(String key) {
        super("A request with Idempotency-Key " + key + " is already being processed");
    }
}