package com.minibank.transfer.client;

/** Supplies the bearer token transfer-service presents to account-service. */
public interface AccessTokenProvider {

    /** @return a valid access token, or null when service authentication is switched off */
    String token();
}
