package com.minibank.account.domain;

import com.minibank.account.domain.exception.subexception.TransferReferenceConflictException;
import java.util.UUID;
import com.minibank.account.domain.controller.TransferController;
import com.minibank.account.domain.exception.subexception.AccountFrozenException;
import com.minibank.account.domain.exception.subexception.AccountNotFoundException;
import com.minibank.account.domain.exception.subexception.InsufficientFundsException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TransferController.class)
@AutoConfigureMockMvc(addFilters = false)   // web slice only; security rules are tested in SecurityConfigTest
class TransferControllerTest {

    private static final String FROM = "1111111111";
    private static final String TO = "2222222222";

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    AccountService accountService;

    @Test
    void validTransferReturns200() throws Exception {
        postTransfer(FROM, TO, "300.00")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.fromAccountNo").value(FROM))
                .andExpect(jsonPath("$.amount").value(300.00));

        // the controller really passed the request on to the service
        then(accountService).should().transferInitiate(
                isNull(), eq(FROM), eq(TO), argThat(a -> a.compareTo(new BigDecimal("300.00")) == 0));
    }

    @Test
    void invalidBodyReturns400() throws Exception {
        postTransfer("123456789", TO, "-5")                 // 9 digits + negative amount
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.fromAccountNo").exists())
                .andExpect(jsonPath("$.errors.amount").exists());

        then(accountService).shouldHaveNoInteractions();    // validation stopped it before the service
    }

    @Test
    void insufficientFundsReturns422() throws Exception {
        willThrow(new InsufficientFundsException(FROM))
                .given(accountService).transferInitiate(any(), any(), any(), any());

        postTransfer(FROM, TO, "300.00")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_FUNDS"));
    }

    @Test
    void frozenAccountReturns409() throws Exception {
        willThrow(new AccountFrozenException(FROM))
                .given(accountService).transferInitiate(any(), any(), any(), any());

        postTransfer(FROM, TO, "300.00")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCOUNT_FROZEN"));
    }

    @Test
    void unknownAccountReturns404() throws Exception {
        willThrow(new AccountNotFoundException(TO))
                .given(accountService).transferInitiate(any(), any(), any(), any());

        postTransfer(FROM, TO, "300.00")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));
    }

    @Test
    void referenceIsPassedOnForIdempotency() throws Exception {
        UUID ref = UUID.fromString("1b9d6bcd-bbfd-4b2d-9b5d-ab8dfbbd4bed");
        mockMvc.perform(post("/v1/transfers").contentType(MediaType.APPLICATION_JSON).content(
                        "{\"fromAccountNo\":\"" + FROM + "\",\"toAccountNo\":\"" + TO + "\",\"amount\":300.00,"
                                + "\"reference\":\"" + ref + "\"}"))
                .andExpect(status().isOk());

        then(accountService).should().transferInitiate(eq(ref), eq(FROM), eq(TO), any());
    }

    @Test
    void reusedReferenceForDifferentTransferReturns409() throws Exception {
        willThrow(new TransferReferenceConflictException(UUID.randomUUID()))
                .given(accountService).transferInitiate(any(), any(), any(), any());

        postTransfer(FROM, TO, "300.00")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TRANSFER_REFERENCE_CONFLICT"));
    }

    private ResultActions postTransfer(String from, String to, String amount) throws Exception {
        return mockMvc.perform(post("/v1/transfers")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"fromAccountNo":"%s","toAccountNo":"%s","amount":%s}
                        """.formatted(from, to, amount)));
    }
}