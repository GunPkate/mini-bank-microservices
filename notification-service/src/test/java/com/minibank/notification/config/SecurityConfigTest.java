package com.minibank.notification.config;

import com.minibank.notification.adapter.in.web.NotificationController;
import com.minibank.notification.application.port.in.FindNotificationsQuery;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;
import java.util.Map;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(NotificationController.class)
@Import(SecurityConfig.class)
class SecurityConfigTest {

    @Autowired MockMvc mvc;
    @MockitoBean FindNotificationsQuery query;

    private static RequestPostProcessor keycloakUser(String role) {
        return jwt().jwt(j -> j.claim("realm_access", Map.of("roles", List.of(role))))
                    .authorities(new KeycloakRealmRoleConverter());
    }

    @Test
    void noTokenIs401() throws Exception {
        mvc.perform(get("/v1/notifications").param("accountNo", "1000000008"))
           .andExpect(status().isUnauthorized());
    }

    @Test
    void customerCanReadNotifications() throws Exception {
        mvc.perform(get("/v1/notifications").param("accountNo", "1000000008").with(keycloakUser("CUSTOMER")))
           .andExpect(status().isOk());
    }

    @Test
    void serviceAccountHasNoBusinessReadingNotifications() throws Exception {
        mvc.perform(get("/v1/notifications").param("accountNo", "1000000008").with(keycloakUser("SERVICE")))
           .andExpect(status().isForbidden());
    }
}
