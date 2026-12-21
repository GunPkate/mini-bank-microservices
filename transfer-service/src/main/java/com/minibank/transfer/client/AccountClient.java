package com.minibank.transfer.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minibank.transfer.observability.CorrelationId;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.net.ConnectException;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Calls account-service to move money and turns every possible answer into one of three outcomes.
 * The important distinction: a refused connection means the request never arrived (safe to fail),
 * while a read timeout or 5xx means it may have been processed (UNKNOWN, must be reconciled).
 *
 * A circuit breaker stops calling account-service while it is failing. Only dependency failures
 * (UNKNOWN, unreachable) count against it; a 4xx such as INSUFFICIENT_FUNDS means account-service
 * is healthy and answered correctly.
 */
@Component
public class AccountClient {

    private static final Logger log = LoggerFactory.getLogger(AccountClient.class);

    /** Code returned when the circuit is open and account-service was not called at all. */
    public static final String CIRCUIT_OPEN = "ACCOUNT_SERVICE_CIRCUIT_OPEN";
    static final String UNAVAILABLE = "ACCOUNT_SERVICE_UNAVAILABLE";
    /** Keycloak did not give us a token, so account-service was not called. */
    static final String TOKEN_UNAVAILABLE = "SERVICE_TOKEN_UNAVAILABLE";

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final CircuitBreaker circuitBreaker;
    private final AccessTokenProvider tokens;
    private final MeterRegistry meterRegistry;

    public AccountClient(RestTemplateBuilder builder,
                         ObjectMapper objectMapper,
                         CircuitBreaker accountServiceCircuitBreaker,
                         AccessTokenProvider tokens,
                         MeterRegistry meterRegistry,
                         @Value("${account-service.base-url}") String baseUrl) {
        this.restTemplate = builder
                .rootUri(baseUrl)
                .setConnectTimeout(Duration.ofSeconds(2))   // unreachable -> fail fast
                .setReadTimeout(Duration.ofSeconds(5))      // no answer in time -> UNKNOWN
                .build();
        this.objectMapper = objectMapper;
        this.circuitBreaker = accountServiceCircuitBreaker;
        this.tokens = tokens;
        this.meterRegistry = meterRegistry;
    }

    /** Codes produced by transfer-service itself, without an answer from account-service. */
    static boolean isLocalRefusal(String code) {
        return CIRCUIT_OPEN.equals(code) || UNAVAILABLE.equals(code) || TOKEN_UNAVAILABLE.equals(code);
    }

    /**
     * @param reference the transfer id: account-service applies a reference at most once, which makes
     *                  retrying an UNKNOWN transfer safe (see TransferReconciler)
     */
    public AccountTransferResult transfer(UUID reference, String from, String to, BigDecimal amount) {
        if (!circuitBreaker.tryAcquirePermission()) {
            // Circuit open: we did not call account-service, so the money certainly did not move
            log.warn("Circuit open, not calling account-service for transfer {} -> {}", from, to);
            return AccountTransferResult.rejected(CIRCUIT_OPEN);
        }

        String token;
        try {
            token = tokens.token();
        } catch (RuntimeException e) {
            // Keycloak problem, not an account-service problem: give the permit back without a verdict
            circuitBreaker.releasePermission();
            log.warn("No service token, not calling account-service for transfer {} -> {}", from, to, e);
            return AccountTransferResult.rejected(TOKEN_UNAVAILABLE);
        }

        long start = System.nanoTime();
        try {
            AccountTransferResult result = callAccountService(reference, from, to, amount, token);
            long elapsed = System.nanoTime() - start;
            // latency per outcome [minibank_account_client_seconds_bucket]: a timeout spike is visible at once
            Timer.builder("minibank.account.client")
                    .tag("outcome", result.getOutcome().name())
                    .publishPercentileHistogram()
                    .register(meterRegistry)
                    .record(elapsed, TimeUnit.NANOSECONDS);
            if (isDependencyFailure(result)) {
                circuitBreaker.onError(elapsed, TimeUnit.NANOSECONDS, new AccountServiceFailure(result.getCode()));
            } else {
                circuitBreaker.onSuccess(elapsed, TimeUnit.NANOSECONDS);
            }
            return result;
        } catch (RuntimeException unexpected) {
            circuitBreaker.onError(System.nanoTime() - start, TimeUnit.NANOSECONDS, unexpected);
            throw unexpected;
        }
    }

    /** Failures of account-service itself, not business refusals. */
    private static boolean isDependencyFailure(AccountTransferResult result) {
        return result.getOutcome() == AccountTransferResult.Outcome.UNKNOWN
                || UNAVAILABLE.equals(result.getCode());
    }

    private AccountTransferResult callAccountService(UUID reference, String from, String to, BigDecimal amount,
                                                     String token) {
        Map<String, Object> body = new HashMap<>();
        body.put("fromAccountNo", from);
        body.put("toAccountNo", to);
        body.put("amount", amount);
        body.put("reference", reference);

        HttpHeaders headers = new HttpHeaders();
        if (token != null) {
            headers.setBearerAuth(token);
        }
        String correlationId = MDC.get(CorrelationId.MDC_KEY);
        if (correlationId != null) {
            headers.set(CorrelationId.HEADER, correlationId);   // same id in account-service's logs
        }

        try {
            restTemplate.postForEntity("/v1/transfers", new HttpEntity<>(body, headers), String.class);
            return AccountTransferResult.completed();

        } catch (HttpClientErrorException e) {
            // 4xx: account-service refused it, nothing moved
            return AccountTransferResult.rejected(readCode(e.getResponseBodyAsString(), e.getRawStatusCode()));

        } catch (HttpServerErrorException e) {
            // 5xx: it may have failed before or after moving the money
            log.warn("account-service returned {} for transfer {} -> {}", e.getRawStatusCode(), from, to);
            return AccountTransferResult.unknown("ACCOUNT_SERVICE_ERROR");

        } catch (ResourceAccessException e) {
            if (e.getCause() instanceof ConnectException) {
                // connection refused: the request never reached account-service
                return AccountTransferResult.rejected(UNAVAILABLE);
            }
            // read timeout (or a connect timeout we can't distinguish): treat cautiously
            log.warn("No response from account-service for transfer {} -> {}", from, to, e);
            return AccountTransferResult.unknown("ACCOUNT_SERVICE_TIMEOUT");
        }
    }

    private String readCode(String json, int status) {
        try {
            ErrorBody error = objectMapper.readValue(json, ErrorBody.class);
            return error.code != null ? error.code : "HTTP_" + status;
        } catch (Exception unreadable) {
            return "HTTP_" + status;
        }
    }

    /** Recorded by the circuit breaker; never thrown to callers. */
    static class AccountServiceFailure extends RuntimeException {
        AccountServiceFailure(String code) {
            super(code, null, false, false);   // no stack trace: it only marks a failed call
        }
    }

    /** The only field we need from account-service's ProblemDetail response. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    static class ErrorBody {
        public String code;
    }
}
