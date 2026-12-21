package com.minibank.account.chaos;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.time.Duration;

/**
 * INCIDENT LAB ONLY (docker-compose.chaos.yml). Never enabled unless chaos.enabled=true.
 *
 * Makes POST /v1/transfers answer late AFTER the transfer has been committed: the dangerous case where
 * the money moved but the caller times out and cannot know it. The response is buffered so the delay
 * really reaches the client (Spring would otherwise flush it before the filter returns).
 */
@Component
@ConditionalOnProperty(name = "chaos.enabled", havingValue = "true")
public class ChaosLatencyFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(ChaosLatencyFilter.class);

    private final Duration latency;

    public ChaosLatencyFilter(@Value("${chaos.transfer-latency:PT6S}") Duration latency) {
        this.latency = latency;
        log.warn("CHAOS ENABLED: POST /v1/transfers responses are delayed by {}", latency);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !("POST".equals(request.getMethod()) && "/v1/transfers".equals(request.getRequestURI()));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        ContentCachingResponseWrapper buffered = new ContentCachingResponseWrapper(response);
        chain.doFilter(request, buffered);      // transfer runs and commits here
        try {
            Thread.sleep(latency.toMillis());   // ...and the answer is late
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        buffered.copyBodyToResponse();
    }
}
