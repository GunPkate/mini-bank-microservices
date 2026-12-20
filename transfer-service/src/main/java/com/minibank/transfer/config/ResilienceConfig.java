package com.minibank.transfer.config;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class ResilienceConfig {

    /** Protects transfer-service (and account-service) when account-service is failing or slow. */
    @Bean
    public CircuitBreaker accountServiceCircuitBreaker(
            @Value("${account-service.circuit-breaker.failure-rate-threshold:50}") float failureRateThreshold,
            @Value("${account-service.circuit-breaker.minimum-number-of-calls:5}") int minimumNumberOfCalls,
            @Value("${account-service.circuit-breaker.sliding-window-size:10}") int slidingWindowSize,
            @Value("${account-service.circuit-breaker.wait-in-open-state:PT10S}") Duration waitInOpenState,
            @Value("${account-service.circuit-breaker.calls-in-half-open-state:2}") int callsInHalfOpenState) {

        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .failureRateThreshold(failureRateThreshold)
                .minimumNumberOfCalls(minimumNumberOfCalls)
                .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                .slidingWindowSize(slidingWindowSize)
                .waitDurationInOpenState(waitInOpenState)
                .permittedNumberOfCallsInHalfOpenState(callsInHalfOpenState)
                .build();

        return CircuitBreaker.of("accountService", config);
    }
}
