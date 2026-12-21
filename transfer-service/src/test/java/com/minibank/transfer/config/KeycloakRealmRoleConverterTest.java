package com.minibank.transfer.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Arrays;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class KeycloakRealmRoleConverterTest {

    private final KeycloakRealmRoleConverter converter = new KeycloakRealmRoleConverter();

    @Test
    void realmRolesBecomeSpringRoles() {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "RS256")
                .claim("realm_access", Map.of("roles", Arrays.asList("CUSTOMER", "ADMIN"))).build();

        assertThat(converter.convert(jwt)).extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_CUSTOMER", "ROLE_ADMIN");
    }

    @Test
    void noRealmAccessClaimMeansNoRoles() {
        assertThat(converter.convert(Jwt.withTokenValue("t").header("alg", "RS256").claim("sub", "x").build())).isEmpty();
    }
}
