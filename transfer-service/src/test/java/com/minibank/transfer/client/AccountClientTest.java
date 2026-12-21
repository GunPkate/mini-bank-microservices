package com.minibank.transfer.client;

import com.minibank.transfer.config.ResilienceConfig;
import com.minibank.transfer.observability.CorrelationId;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.slf4j.MDC;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.client.RestClientTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;

import java.math.BigDecimal;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** Only AccountClient + a fake HTTP server; nothing goes over the network. */
@RestClientTest(AccountClient.class)
@Import(ResilienceConfig.class)
@TestPropertySource(properties = "account-service.base-url=http://account-service")
class AccountClientTest {

    private static final String URL = "/v1/transfers";
    private static final UUID REF = UUID.fromString("1b9d6bcd-bbfd-4b2d-9b5d-ab8dfbbd4bed");

    @Autowired
    AccountClient client;

    @Autowired
    MockRestServiceServer server;

    @Autowired
    CircuitBreaker circuitBreaker;

    @Autowired
    SwitchableToken tokens;

    @Autowired
    MeterRegistry meters;

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    /** Stands in for Keycloak: returns a fixed token, or fails on demand. */
    static class SwitchableToken implements AccessTokenProvider {
        volatile boolean keycloakDown;

        @Override
        public String token() {
            if (keycloakDown) {
                throw new IllegalStateException("Keycloak unreachable");
            }
            return "test-token";
        }
    }

    @TestConfiguration
    static class TokenConfig {
        @Bean
        SwitchableToken switchableToken() {
            return new SwitchableToken();
        }

        @Bean
        MeterRegistry meterRegistry() {
            return new SimpleMeterRegistry();
        }
    }

    @BeforeEach
    void closeCircuit() {
        circuitBreaker.reset();   // the Spring context (and the breaker) is shared between tests
        tokens.keycloakDown = false;
    }

    private AccountTransferResult call() {
        return client.transfer(REF, "1000000008", "1000000016", new BigDecimal("300.00"));
    }

    @Test
    void successIsCompletedAndSendsTheRightBody() {
        server.expect(requestTo(URL))
              .andExpect(method(HttpMethod.POST))
              .andExpect(header("Authorization", "Bearer test-token"))      // service token from Keycloak
              .andExpect(jsonPath("$.fromAccountNo").value("1000000008"))
              .andExpect(jsonPath("$.toAccountNo").value("1000000016"))
              .andExpect(jsonPath("$.amount").value(300.00))
              .andExpect(jsonPath("$.reference").value(REF.toString()))   // makes retries safe on account-service
              .andRespond(withSuccess("{\"status\":\"COMPLETED\"}", MediaType.APPLICATION_JSON));

        assertThat(call().getOutcome()).isEqualTo(AccountTransferResult.Outcome.COMPLETED);
        server.verify();
    }

    @Test
    void insufficientFundsIsRejectedWithCode() {
        server.expect(requestTo(URL))
              .andRespond(withStatus(HttpStatus.UNPROCESSABLE_ENTITY)
                      .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                      .body("{\"status\":422,\"code\":\"INSUFFICIENT_FUNDS\"}"));

        AccountTransferResult result = call();

        assertThat(result.getOutcome()).isEqualTo(AccountTransferResult.Outcome.REJECTED);
        assertThat(result.getCode()).isEqualTo("INSUFFICIENT_FUNDS");
    }

    @Test
    void unknownAccountIsRejectedWithCode() {
        server.expect(requestTo(URL))
              .andRespond(withStatus(HttpStatus.NOT_FOUND)
                      .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                      .body("{\"status\":404,\"code\":\"ACCOUNT_NOT_FOUND\"}"));

        assertThat(call().getCode()).isEqualTo("ACCOUNT_NOT_FOUND");
    }

    @Test
    void clientErrorWithoutCodeFallsBackToHttpStatus() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.BAD_REQUEST));

        AccountTransferResult result = call();

        assertThat(result.getOutcome()).isEqualTo(AccountTransferResult.Outcome.REJECTED);
        assertThat(result.getCode()).isEqualTo("HTTP_400");
    }

    @Test
    void serverErrorIsUnknown() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertThat(call().getOutcome()).isEqualTo(AccountTransferResult.Outcome.UNKNOWN);
    }

    @Test
    void readTimeoutIsUnknown() {
        server.expect(requestTo(URL)).andRespond(request -> {
            throw new SocketTimeoutException("Read timed out");
        });

        AccountTransferResult result = call();

        assertThat(result.getOutcome()).isEqualTo(AccountTransferResult.Outcome.UNKNOWN);
        assertThat(result.getCode()).isEqualTo("ACCOUNT_SERVICE_TIMEOUT");
    }

    @Test
    void connectionRefusedIsRejected() {
        server.expect(requestTo(URL)).andRespond(request -> {
            throw new ConnectException("Connection refused");
        });

        AccountTransferResult result = call();

        assertThat(result.getOutcome()).isEqualTo(AccountTransferResult.Outcome.REJECTED);
        assertThat(result.getCode()).isEqualTo("ACCOUNT_SERVICE_UNAVAILABLE");
    }

    // ---------- circuit breaker ----------

    @Test
    void repeatedServerErrorsOpenTheCircuitAndStopCalling() {
        server.expect(ExpectedCount.times(5), requestTo(URL))
              .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        for (int i = 0; i < 5; i++) {
            assertThat(call().getOutcome()).isEqualTo(AccountTransferResult.Outcome.UNKNOWN);
        }
        assertThat(circuitBreaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);

        AccountTransferResult sixth = call();   // must not reach the server

        assertThat(sixth.getOutcome()).isEqualTo(AccountTransferResult.Outcome.REJECTED);
        assertThat(sixth.getCode()).isEqualTo(AccountClient.CIRCUIT_OPEN);
        server.verify();                        // exactly 5 requests were made
    }

    @Test
    void businessRefusalsDoNotOpenTheCircuit() {
        server.expect(ExpectedCount.times(6), requestTo(URL))
              .andRespond(withStatus(HttpStatus.UNPROCESSABLE_ENTITY)
                      .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                      .body("{\"code\":\"INSUFFICIENT_FUNDS\"}"));

        for (int i = 0; i < 6; i++) {
            assertThat(call().getCode()).isEqualTo("INSUFFICIENT_FUNDS");
        }

        assertThat(circuitBreaker.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
        server.verify();                        // every call reached account-service
    }

    @Test
    void halfOpenCircuitClosesAgainAfterSuccessfulCalls() {
        circuitBreaker.transitionToOpenState();
        circuitBreaker.transitionToHalfOpenState();   // what happens after wait-in-open-state
        server.expect(ExpectedCount.times(2), requestTo(URL))
              .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        call();
        call();

        assertThat(circuitBreaker.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    void noServiceTokenMeansAccountServiceIsNotCalledAndCircuitIsNotBlamed() {
        tokens.keycloakDown = true;

        AccountTransferResult result = call();

        assertThat(result.getOutcome()).isEqualTo(AccountTransferResult.Outcome.REJECTED);   // nothing moved
        assertThat(result.getCode()).isEqualTo(AccountClient.TOKEN_UNAVAILABLE);
        assertThat(circuitBreaker.getMetrics().getNumberOfBufferedCalls()).isZero();
        server.verify();   // no request was expected, none was made
    }

    @Test
    void correlationIdIsForwardedAndLatencyIsRecorded() {
        MDC.put(CorrelationId.MDC_KEY, "corr-123");
        server.expect(requestTo(URL))
              .andExpect(header(CorrelationId.HEADER, "corr-123"))     // same id in account-service's logs
              .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        call();

        server.verify();
        assertThat(meters.get("minibank.account.client").tag("outcome", "COMPLETED").timer().count()).isEqualTo(1);
    }

    @Test
    void onlyAnswersFromAccountServiceAreDefinitive() {
        assertThat(AccountTransferResult.completed().isDefinitive()).isTrue();
        assertThat(AccountTransferResult.rejected("INSUFFICIENT_FUNDS").isDefinitive()).isTrue();
        assertThat(AccountTransferResult.rejected(AccountClient.CIRCUIT_OPEN).isDefinitive()).isFalse();
        assertThat(AccountTransferResult.rejected(AccountClient.UNAVAILABLE).isDefinitive()).isFalse();
        assertThat(AccountTransferResult.rejected(AccountClient.TOKEN_UNAVAILABLE).isDefinitive()).isFalse();
        assertThat(AccountTransferResult.unknown("ACCOUNT_SERVICE_TIMEOUT").isDefinitive()).isFalse();
    }
}
