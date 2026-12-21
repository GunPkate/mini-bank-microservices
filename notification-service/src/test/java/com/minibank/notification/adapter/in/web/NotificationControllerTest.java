package com.minibank.notification.adapter.in.web;

import com.minibank.notification.application.port.in.FindNotificationsQuery;
import com.minibank.notification.domain.Notification;
import com.minibank.notification.domain.NotificationType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(NotificationController.class)
@AutoConfigureMockMvc(addFilters = false)   // web slice only; security rules are tested in SecurityConfigTest
class NotificationControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean FindNotificationsQuery query;

    @Test
    void returnsLatestNotificationsForAccount() throws Exception {
        given(query.latestFor("1000000008", 20)).willReturn(List.of(new Notification(UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), "1000000008", NotificationType.DEBIT,
                new BigDecimal("300.00"), "Transferred 300.00 THB to account xxxxxx0016", Instant.now())));

        mvc.perform(get("/v1/notifications").param("accountNo", "1000000008"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].type").value("DEBIT"))
                .andExpect(jsonPath("$[0].amount").value(300.00))
                .andExpect(jsonPath("$[0].message").value("Transferred 300.00 THB to account xxxxxx0016"));
    }

    @Test
    void invalidAccountNumberIs400() throws Exception {
        mvc.perform(get("/v1/notifications").param("accountNo", "12ab"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void limitAboveMaximumIs400() throws Exception {
        mvc.perform(get("/v1/notifications").param("accountNo", "1000000008").param("limit", "500"))
                .andExpect(status().isBadRequest());
    }
}
