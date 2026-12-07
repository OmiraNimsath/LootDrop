package com.omiranimsath.lootdrop.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RequestIdFilterTest {

    @Test
    void logLinesWrittenDuringTheRequestCarryItsIdAndLaterOnesDoNot() throws Exception {
        AtomicReference<String> duringRequest = new AtomicReference<>();
        MockFilterChain chain = new MockFilterChain() {
            @Override
            public void doFilter(jakarta.servlet.ServletRequest request, jakarta.servlet.ServletResponse response) {
                duringRequest.set(MDC.get(RequestIdFilter.MDC_KEY));
            }
        };
        MockHttpServletResponse response = new MockHttpServletResponse();

        new RequestIdFilter().doFilter(new MockHttpServletRequest(), response, chain);

        assertThat(duringRequest.get()).isNotBlank().isEqualTo(response.getHeader(RequestIdFilter.HEADER));
        // The thread goes back to the pool; the next request on it must not inherit this ID.
        assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
    }
}
