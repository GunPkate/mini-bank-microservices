package com.minibank.account.domain;

import com.minibank.account.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.jayway.jsonpath.JsonPath;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AccountApiEndToEndTest {

    @Autowired
    MockMvc mockMvc;
    @Autowired
    AccountRepo repo;

    // A JWT as Keycloak would issue it; the signature check is skipped, the authorization rules are real
    private static RequestPostProcessor as(String role) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @BeforeEach
    void cleanUp() {
        repo.deleteAll();
    }

    @Test
    void openTwoAccountsTransferAndReadBalances() throws Exception {
        String a = openAccount("1000.00");
        String b = openAccount("500.00");

        mockMvc.perform(post("/v1/transfers").with(as("SERVICE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fromAccountNo":"%s","toAccountNo":"%s","amount":300.00}
                                """.formatted(a, b)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/v1/accounts/" + a).with(as("CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(700.00));
        mockMvc.perform(get("/v1/accounts/" + b).with(as("CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(800.00));
    }

    @Test
    void customerCannotMoveMoneyDirectlyAndAnonymousIsRejected() throws Exception {
        String a = openAccount("1000.00");
        String b = openAccount("500.00");
        String body = """
                {"fromAccountNo":"%s","toAccountNo":"%s","amount":300.00}
                """.formatted(a, b);

        mockMvc.perform(post("/v1/transfers").with(as("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());                   // must go through transfer-service
        mockMvc.perform(post("/v1/transfers").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());                // no token at all
        mockMvc.perform(get("/v1/accounts/" + a).with(as("CUSTOMER")))
                .andExpect(jsonPath("$.balance").value(1000.00));     // nothing moved
    }

    private String openAccount(String deposit) throws Exception {
        String json = mockMvc.perform(post("/v1/accounts").with(as("CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"customerId":"cust-001","accountType":"SAVINGS","initialDeposit":%s}
                                """.formatted(deposit)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.accountNumber");      // com.jayway.jsonpath.JsonPath
    }
}