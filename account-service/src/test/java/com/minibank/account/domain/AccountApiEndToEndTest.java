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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AccountApiEndToEndTest {

    @Autowired
    MockMvc mockMvc;
    @Autowired
    AccountRepo repo;

    @BeforeEach
    void cleanUp() {
        repo.deleteAll();
    }

    @Test
    void openTwoAccountsTransferAndReadBalances() throws Exception {
        String a = openAccount("1000.00");
        String b = openAccount("500.00");

        mockMvc.perform(post("/v1/transfers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fromAccountNo":"%s","toAccountNo":"%s","amount":300.00}
                                """.formatted(a, b)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/v1/accounts/" + a))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(700.00));
        mockMvc.perform(get("/v1/accounts/" + b))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(800.00));}

    private String openAccount(String deposit) throws Exception {
        String json = mockMvc.perform(post("/v1/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"customerId":"cust-001","accountType":"SAVINGS","initialDeposit":%s}
                                """.formatted(deposit)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.accountNumber");      // com.jayway.jsonpath.JsonPath
    }
}