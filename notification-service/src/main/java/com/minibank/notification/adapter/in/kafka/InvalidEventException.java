package com.minibank.notification.adapter.in.kafka;

/** A message that can never be processed (poison pill): sent to the dead-letter topic without retries. */
public class InvalidEventException extends RuntimeException {

    public InvalidEventException(String message, Throwable cause) {
        super(message, cause);
    }
}
