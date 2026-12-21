package com.minibank.account.config;

import com.minibank.account.domain.AccountService;
import com.minibank.account.domain.controller.AccountController;
import com.minibank.account.domain.controller.TransferController;
import com.minibank.account.domain.exception.subexception.AccountNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;
import java.util.Map;

import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Authorization rules only: the service is mocked, the JWT carries Keycloak-style realm roles. */
@WebMvcTest({AccountController.class, TransferController.class})
@Import(SecurityConfig.class)
class SecurityConfigTest {

    private static final String TRANSFER = """
            {"fromAccountNo":"1000000008","toAccountNo":"1000000016","amount":300.00}
            """;

    @Autowired MockMvc mvc;
    @MockitoBean AccountService accountService;

    /** Token with {"realm_access":{"roles":[role]}} mapped by our real KeycloakRealmRoleConverter. */
    private static RequestPostProcessor keycloakUser(String role) {
        return jwt().jwt(j -> j.claim("realm_access", Map.of("roles", List.of(role))))
                    .authorities(new KeycloakRealmRoleConverter());
    }

    @Test
    void noTokenIs401() throws Exception {
        mvc.perform(get("/v1/accounts/1000000008")).andExpect(status().isUnauthorized());
    }

    @Test
    void customerPassesSecurityForReadingAccounts() throws Exception {
        given(accountService.getAccount("1000000008")).willThrow(new AccountNotFoundException("1000000008"));
        mvc.perform(get("/v1/accounts/1000000008").with(keycloakUser("CUSTOMER")))
           .andExpect(status().isNotFound());                // reached the controller: security let it through
    }

    @Test
    void customerCannotCallTransferDirectly() throws Exception {
        mvc.perform(post("/v1/transfers").with(keycloakUser("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content(TRANSFER))
           .andExpect(status().isForbidden());
    }

    @Test
    void serviceAccountCanTransfer() throws Exception {
        mvc.perform(post("/v1/transfers").with(keycloakUser("SERVICE"))
                        .contentType(MediaType.APPLICATION_JSON).content(TRANSFER))
           .andExpect(status().isOk());
    }

    @Test
    void serviceAccountCannotOpenAccounts() throws Exception {
        mvc.perform(post("/v1/accounts").with(keycloakUser("SERVICE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":\"c1\",\"accountType\":\"SAVINGS\",\"initialDeposit\":1000.00}"))
           .andExpect(status().isForbidden());
    }
}
