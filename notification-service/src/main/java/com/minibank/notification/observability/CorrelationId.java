package com.minibank.notification.observability;

import java.util.UUID;
import java.util.regex.Pattern;

/** One id per business request, carried through HTTP headers, the outbox and Kafka headers into every log line. */
public final class CorrelationId {

    public static final String HEADER = "X-Correlation-Id";
    public static final String MDC_KEY = "correlationId";

    // accept only short, safe ids from callers: no log injection, no unbounded values
    private static final Pattern VALID = Pattern.compile("[A-Za-z0-9-]{1,64}");

    private CorrelationId() {
    }

    /** The caller's id if it is well-formed, otherwise a new one. */
    public static String acceptOrCreate(String incoming) {
        return incoming != null && VALID.matcher(incoming).matches() ? incoming : UUID.randomUUID().toString();
    }
}
