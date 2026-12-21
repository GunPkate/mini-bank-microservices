package com.minibank.transfer.config;

import com.minibank.transfer.api.TransferController;
import com.minibank.transfer.domain.Transfer;
import com.minibank.transfer.exception.TransferNotFoundException;
import com.minibank.transfer.service.TransferService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TransferController.class)
@Import(SecurityConfig.class)
class SecurityConfigTest {

    private static final String BODY = "{\"fromAccountNo\":\"1000000008\",\"toAccountNo\":\"1000000016\",\"amount\":300.00}";

    @Autowired MockMvc mvc;
    @MockBean TransferService service;

    private static RequestPostProcessor keycloakUser(String role) {
        return jwt().jwt(j -> j.claim("realm_access", Map.of("roles", Collections.singletonList(role))))
                    .authorities(new KeycloakRealmRoleConverter());
    }

    @Test
    void noTokenIs401() throws Exception {
        mvc.perform(post("/v1/transfers").header("Idempotency-Key", "k1")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
           .andExpect(status().isUnauthorized());
    }

    @Test
    void customerCanCreateTransfer() throws Exception {
        Transfer t = Transfer.initiate("k1", "1000000008", "1000000016", new BigDecimal("300.00"), Clock.systemUTC());
        t.markCompleted(Clock.systemUTC());
        given(service.createTransfer(any(), any(), any(), any())).willReturn(t);

        mvc.perform(post("/v1/transfers").with(keycloakUser("CUSTOMER")).header("Idempotency-Key", "k1")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
           .andExpect(status().isCreated());
    }

    @Test
    void adminCanReadButNotCreate() throws Exception {
        UUID id = UUID.randomUUID();
        given(service.getTransfer(id)).willThrow(new TransferNotFoundException(id));

        mvc.perform(get("/v1/transfers/" + id).with(keycloakUser("ADMIN")))
           .andExpect(status().isNotFound());                    // passed security
        mvc.perform(post("/v1/transfers").with(keycloakUser("ADMIN")).header("Idempotency-Key", "k2")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
           .andExpect(status().isForbidden());
    }

    @Test
    void serviceRoleCannotUseTheCustomerApi() throws Exception {
        mvc.perform(post("/v1/transfers").with(keycloakUser("SERVICE")).header("Idempotency-Key", "k3")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
           .andExpect(status().isForbidden());
    }
}
