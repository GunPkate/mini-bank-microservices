package com.minibank.account.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class KeycloakRealmRoleConverterTest {

    private final KeycloakRealmRoleConverter converter = new KeycloakRealmRoleConverter();

    private static Jwt.Builder token() {
        return Jwt.withTokenValue("t").header("alg", "RS256").subject("alice");
    }

    @Test
    void realmRolesBecomeSpringRoles() {
        Jwt jwt = token().claim("realm_access", Map.of("roles", List.of("CUSTOMER", "offline_access"))).build();

        assertThat(converter.convert(jwt)).extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_CUSTOMER", "ROLE_offline_access");
    }

    @Test
    void tokenWithoutRealmRolesHasNoAuthorities() {
        assertThat(converter.convert(token().claim("scope", "openid").build())).isEmpty();
    }
}
