package com.minibank.transfer.api;

import com.minibank.transfer.domain.Transfer;
import com.minibank.transfer.exception.IdempotencyKeyReusedException;
import com.minibank.transfer.exception.RequestInProgressException;
import com.minibank.transfer.exception.TransferNotFoundException;
import com.minibank.transfer.service.TransferService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Web layer only; TransferService is a mock (Boot 2.7: @MockBean). */
@WebMvcTest(TransferController.class)
@AutoConfigureMockMvc(addFilters = false)   // web slice only; security rules are tested in SecurityConfigTest
class TransferControllerTest {

    private static final String KEY = "key-001";
    private static final String FROM = "1000000008";
    private static final String TO = "1000000016";
    private static final String VALID_BODY =
            "{\"fromAccountNo\":\"" + FROM + "\",\"toAccountNo\":\"" + TO + "\",\"amount\":300.00}";

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-20T03:00:00Z"), ZoneOffset.UTC);

    @Autowired
    MockMvc mvc;

    @MockBean
    TransferService transferService;

    private Transfer pending() {
        return Transfer.initiate(KEY, FROM, TO, new BigDecimal("300.00"), clock);
    }

    private ResultActions postTransfer(String body) throws Exception {
        return mvc.perform(post("/v1/transfers")
                .header(TransferController.IDEMPOTENCY_KEY, KEY)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    @Test
    void completedTransferReturns201WithLocation() throws Exception {
        Transfer completed = pending();
        completed.markCompleted(clock);
        given(transferService.createTransfer(eq(KEY), eq(FROM), eq(TO), any(BigDecimal.class))).willReturn(completed);

        postTransfer(VALID_BODY)
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/v1/transfers/" + completed.getId()))
                .andExpect(jsonPath("$.id").value(completed.getId().toString()))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.failureCode").doesNotExist());
    }

    @Test
    void failedTransferReturns201WithFailureCode() throws Exception {
        Transfer failed = pending();
        failed.markFailed("INSUFFICIENT_FUNDS", clock);
        given(transferService.createTransfer(any(), any(), any(), any())).willReturn(failed);

        postTransfer(VALID_BODY)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.failureCode").value("INSUFFICIENT_FUNDS"));
    }

    @Test
    void unknownOutcomeReturns202() throws Exception {
        Transfer unknown = pending();
        unknown.markUnknown(clock);
        given(transferService.createTransfer(any(), any(), any(), any())).willReturn(unknown);

        postTransfer(VALID_BODY)
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("UNKNOWN"));
    }

    @Test
    void missingIdempotencyKeyIs400() throws Exception {
        mvc.perform(post("/v1/transfers").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REQUIRED"));

        then(transferService).shouldHaveNoInteractions();
    }

    @Test
    void tooLongIdempotencyKeyIs400() throws Exception {
        String key65 = new String(new char[65]).replace('\0', 'k');   // Java 11 also has "k".repeat(65)

        mvc.perform(post("/v1/transfers")
                        .header(TransferController.IDEMPOTENCY_KEY, key65)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        then(transferService).shouldHaveNoInteractions();
    }

    @Test
    void invalidBodyIs400WithFieldErrors() throws Exception {
        postTransfer("{\"fromAccountNo\":\"123\",\"toAccountNo\":\"" + TO + "\",\"amount\":-5}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.fromAccountNo").exists())
                .andExpect(jsonPath("$.errors.amount").exists());

        then(transferService).shouldHaveNoInteractions();
    }

    @Test
    void requestInProgressIs409() throws Exception {
        given(transferService.createTransfer(any(), any(), any(), any()))
                .willThrow(new RequestInProgressException(KEY));

        postTransfer(VALID_BODY)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REQUEST_IN_PROGRESS"));
    }

    @Test
    void reusedKeyWithDifferentBodyIs422() throws Exception {
        given(transferService.createTransfer(any(), any(), any(), any()))
                .willThrow(new IdempotencyKeyReusedException(KEY));

        postTransfer(VALID_BODY)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
    }

    @Test
    void sameAccountIs400() throws Exception {
        given(transferService.createTransfer(any(), any(), any(), any()))
                .willThrow(new IllegalArgumentException("Cannot transfer to the same account"));

        postTransfer("{\"fromAccountNo\":\"" + FROM + "\",\"toAccountNo\":\"" + FROM + "\",\"amount\":1.00}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TRANSFER"));
    }

    @Test
    void redisDownIs503() throws Exception {
        given(transferService.createTransfer(any(), any(), any(), any()))
                .willThrow(new RedisConnectionFailureException("Connection refused"));

        postTransfer(VALID_BODY)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"));
    }

    @Test
    void getExistingTransferReturns200() throws Exception {
        Transfer t = pending();
        given(transferService.getTransfer(t.getId())).willReturn(t);

        mvc.perform(get("/v1/transfers/" + t.getId()))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("PENDING"))
           .andExpect(jsonPath("$.amount").value(300.00));
    }

    @Test
    void getUnknownTransferReturns404() throws Exception {
        UUID id = UUID.randomUUID();
        given(transferService.getTransfer(id)).willThrow(new TransferNotFoundException(id));

        mvc.perform(get("/v1/transfers/" + id))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.code").value("TRANSFER_NOT_FOUND"));
    }

    @Test
    void malformedIdIs400() throws Exception {
        mvc.perform(get("/v1/transfers/not-a-uuid"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }
}
