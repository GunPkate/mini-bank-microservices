package com.minibank.transfer.observability;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class CorrelationIdFilterTest {

    private final CorrelationIdFilter filter = new CorrelationIdFilter();

    /** Runs the filter and returns the MDC value seen by the "controller". */
    private String run(MockHttpServletRequest request, MockHttpServletResponse response) throws Exception {
        AtomicReference<String> seen = new AtomicReference<>();
        HttpServlet servlet = new HttpServlet() {
            @Override
            protected void service(HttpServletRequest req, HttpServletResponse res) {
                seen.set(MDC.get(CorrelationId.MDC_KEY));
            }
        };
        filter.doFilter(request, response, new MockFilterChain(servlet));
        return seen.get();
    }

    @Test
    void wellFormedIncomingIdIsKeptAndEchoed() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(CorrelationId.HEADER, "abc-123");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThat(run(request, response)).isEqualTo("abc-123");
        assertThat(response.getHeader(CorrelationId.HEADER)).isEqualTo("abc-123");
        assertThat(MDC.get(CorrelationId.MDC_KEY)).isNull();          // cleaned up after the request
    }

    @Test
    void missingOrMaliciousIdIsReplaced() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(CorrelationId.HEADER, "evil\nFAKE LOG LINE");   // log injection attempt
        MockHttpServletResponse response = new MockHttpServletResponse();

        String id = run(request, response);

        assertThat(id).isNotEqualTo("evil\nFAKE LOG LINE").hasSize(36);  // a fresh UUID
        assertThat(response.getHeader(CorrelationId.HEADER)).isEqualTo(id);
    }
}
