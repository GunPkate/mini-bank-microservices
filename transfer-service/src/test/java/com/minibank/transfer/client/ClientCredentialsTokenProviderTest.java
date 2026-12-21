package com.minibank.transfer.client;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.client.RestClientTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@RestClientTest(ClientCredentialsTokenProvider.class)
@TestPropertySource(properties = {
        "minibank.security.service-token.token-uri=http://keycloak/realms/minibank/protocol/openid-connect/token",
        "minibank.security.service-token.client-id=transfer-service",
        "minibank.security.service-token.client-secret=s3cret"})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)   // the provider caches its token
class ClientCredentialsTokenProviderTest {

    private static final String TOKEN_URI = "http://keycloak/realms/minibank/protocol/openid-connect/token";

    @Autowired ClientCredentialsTokenProvider provider;
    @Autowired MockRestServiceServer server;
    @Autowired MutableClock clock;

    static class MutableClock extends Clock {
        Instant now = Instant.parse("2026-12-21T01:00:00Z");
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    @TestConfiguration
    static class ClockConfig {
        @Bean
        MutableClock clock() {
            return new MutableClock();
        }
    }

    private static String token(String value) {
        return "{\"access_token\":\"" + value + "\",\"expires_in\":300,\"token_type\":\"Bearer\"}";
    }

    @Test
    void usesClientCredentialsGrantWithBasicAuth() {
        String basic = Base64.getEncoder().encodeToString("transfer-service:s3cret".getBytes(StandardCharsets.UTF_8));
        server.expect(requestTo(TOKEN_URI))
              .andExpect(method(HttpMethod.POST))
              .andExpect(header("Authorization", "Basic " + basic))
              .andExpect(content().string("grant_type=client_credentials"))
              .andRespond(withSuccess(token("t1"), MediaType.APPLICATION_JSON));

        assertThat(provider.token()).isEqualTo("t1");
        server.verify();
    }

    @Test
    void cachesTokenUntilShortlyBeforeExpiry() {
        server.expect(ExpectedCount.once(), requestTo(TOKEN_URI))
              .andRespond(withSuccess(token("t1"), MediaType.APPLICATION_JSON));
        server.expect(ExpectedCount.once(), requestTo(TOKEN_URI))
              .andRespond(withSuccess(token("t2"), MediaType.APPLICATION_JSON));

        assertThat(provider.token()).isEqualTo("t1");
        clock.now = clock.now.plus(Duration.ofSeconds(200));
        assertThat(provider.token()).isEqualTo("t1");          // still valid: no second request

        clock.now = clock.now.plus(Duration.ofSeconds(80));    // 280 s: inside the 30 s refresh margin
        assertThat(provider.token()).isEqualTo("t2");
        server.verify();
    }

    @Test
    void responseWithoutTokenIsAnError() {
        server.expect(requestTo(TOKEN_URI)).andRespond(withSuccess("{\"error\":\"x\"}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> provider.token()).isInstanceOf(IllegalStateException.class);
    }
}
