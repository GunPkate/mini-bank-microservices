package com.minibank.transfer.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * OAuth2 client-credentials grant against Keycloak: transfer-service authenticates as itself
 * (realm role SERVICE), not as the customer. The token is cached and renewed 30 s before it expires.
 *
 * Hand-written on purpose (Boot 2.7's OAuth2 client support for RestTemplate is clumsy); Boot 3+/Security 6
 * offers OAuth2ClientHttpRequestInterceptor for RestClient instead (see MIGRATION-NOTES.md).
 */
@Component
public class ClientCredentialsTokenProvider implements AccessTokenProvider {

    static final Duration REFRESH_MARGIN = Duration.ofSeconds(30);

    private final RestTemplate restTemplate;
    private final String tokenUri;
    private final String clientId;
    private final String clientSecret;
    private final Clock clock;

    private String token;
    private Instant expiresAt = Instant.EPOCH;

    public ClientCredentialsTokenProvider(RestTemplateBuilder builder,
                                          @Value("${minibank.security.service-token.token-uri}") String tokenUri,
                                          @Value("${minibank.security.service-token.client-id}") String clientId,
                                          @Value("${minibank.security.service-token.client-secret}") String clientSecret,
                                          Clock clock) {
        this.restTemplate = builder
                .setConnectTimeout(Duration.ofSeconds(2))
                .setReadTimeout(Duration.ofSeconds(3))
                .build();
        this.tokenUri = tokenUri;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.clock = clock;
    }

    @Override
    public synchronized String token() {
        if (token == null || !Instant.now(clock).isBefore(expiresAt.minus(REFRESH_MARGIN))) {
            fetch();
        }
        return token;
    }

    private void fetch() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        headers.setBasicAuth(clientId, clientSecret);                 // client_secret_basic
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");

        TokenResponse response = restTemplate.postForObject(tokenUri, new HttpEntity<>(form, headers), TokenResponse.class);
        if (response == null || response.accessToken == null) {
            throw new IllegalStateException("Token endpoint returned no access_token");
        }
        this.token = response.accessToken;
        this.expiresAt = Instant.now(clock).plusSeconds(response.expiresIn);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    static class TokenResponse {
        @JsonProperty("access_token") public String accessToken;
        @JsonProperty("expires_in") public long expiresIn;
    }
}
