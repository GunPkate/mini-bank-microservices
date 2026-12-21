package com.minibank.account.chaos;

import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class ChaosLatencyFilterTest {

    private final ChaosLatencyFilter filter = new ChaosLatencyFilter(Duration.ofMillis(300));

    private final HttpServlet controller = new HttpServlet() {
        @Override
        protected void service(HttpServletRequest req, HttpServletResponse res) throws IOException {
            res.getWriter().write("{\"status\":\"COMPLETED\"}");
            res.flushBuffer();               // Spring does this too; the wrapper must swallow it
        }
    };

    @Test
    void transferResponseArrivesLateButComplete() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/v1/transfers");
        MockHttpServletResponse response = new MockHttpServletResponse();

        long start = System.nanoTime();
        filter.doFilter(request, response, new MockFilterChain(controller));

        assertThat(Duration.ofNanos(System.nanoTime() - start)).isGreaterThanOrEqualTo(Duration.ofMillis(300));
        assertThat(response.getContentAsString()).isEqualTo("{\"status\":\"COMPLETED\"}");
    }

    @Test
    void otherRequestsAreNotDelayed() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/v1/accounts/1000000008");

        long start = System.nanoTime();
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain(controller));

        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofMillis(300));
    }
}
