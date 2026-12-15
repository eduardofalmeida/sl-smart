package com.slsmart.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RequestIdFilterTest {

    private final RequestIdFilter filter = new RequestIdFilter();

    @Test
    void acceptsSafeClientIdentifier() {
        assertThat(RequestIdFilter.resolve("pdv-01.req_ABC123")).isEqualTo("pdv-01.req_ABC123");
    }

    @Test
    void replacesMissingTooShortTooLongOrUnsafeIdentifiers() {
        assertThat(RequestIdFilter.resolve(null)).hasSize(36);
        assertThat(RequestIdFilter.resolve("curto")).hasSize(36);
        assertThat(RequestIdFilter.resolve("a".repeat(65))).hasSize(36);
        assertThat(RequestIdFilter.resolve("id com espaço\nquebra")).hasSize(36);
    }

    @Test
    void exposesIdentifierInMdcDuringRequestAndClearsAfterwards() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/teste");
        request.addHeader(RequestIdFilter.HEADER, "correlacao-0001");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> seenInMdc = new AtomicReference<>();

        filter.doFilter(request, response, new MockFilterChain() {
            @Override
            public void doFilter(jakarta.servlet.ServletRequest req, jakarta.servlet.ServletResponse res) {
                seenInMdc.set(MDC.get(RequestIdFilter.MDC_KEY));
            }
        });

        assertThat(seenInMdc.get()).isEqualTo("correlacao-0001");
        assertThat(response.getHeader(RequestIdFilter.HEADER)).isEqualTo("correlacao-0001");
        assertThat(RequestIdFilter.currentRequestId(request)).isEqualTo("correlacao-0001");
        assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
    }
}
