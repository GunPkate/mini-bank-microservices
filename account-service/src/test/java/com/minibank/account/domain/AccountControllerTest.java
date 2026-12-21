package com.minibank.account.domain;

import com.minibank.account.domain.controller.AccountController;
import com.minibank.account.domain.exception.subexception.AccountNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AccountController.class)
@AutoConfigureMockMvc(addFilters = false)   // web slice only; security rules are tested in SecurityConfigTest
class AccountControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    AccountService accountService;

    @Test
    void getAccountReturns200() throws Exception {
        given(accountService.getAccount("1000000016"))
                .willReturn(new Account("1000000016", new BigDecimal("1000.00")));

        mockMvc.perform(get("/v1/accounts/1000000016"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountNumber").value("1000000016"))
                .andExpect(jsonPath("$.balance").value(1000.00))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void unknownAccountReturns404() throws Exception {
        given(accountService.getAccount("9999999999"))
                .willThrow(new AccountNotFoundException("9999999999"));

        mockMvc.perform(get("/v1/accounts/9999999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));
    }

    @Test
    void createAccountReturns201WithLocation() throws Exception {
        given(accountService.openAccount("cust-001", AccountType.SAVINGS, new BigDecimal("1000.00")))
                .willReturn(new Account("1000000016", new BigDecimal("1000.00")));

        mockMvc.perform(post("/v1/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {"customerId":"cust-001","accountType":"SAVINGS","initialDeposit":1000.00}
                            """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/v1/accounts/1000000016"))
                .andExpect(jsonPath("$.accountNumber").value("1000000016"));
    }

    @Test
    void createAccountWithLowDepositReturns400() throws Exception {
        mockMvc.perform(post("/v1/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {"customerId":"cust-001","accountType":"SAVINGS","initialDeposit":100.00}
                            """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.initialDeposit").exists());
    }
}