package com.slsmart.shared.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ProblemDetailFactory;
import jakarta.servlet.FilterChain;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class PublicRateLimitFilterTest {

    /** Os mesmos valores padrão de {@code application.yml}. */
    private static final PublicRateLimitFilter.Limits PRODUCTION = new PublicRateLimitFilter.Limits(120, 20, 10);

    private final ProblemDetailFactory factory = new ProblemDetailFactory(
            Clock.fixed(Instant.parse("2026-11-03T15:00:00Z"), ZoneOffset.UTC));
    private final FilterChain chain = mock(FilterChain.class);

    @Test
    void blocksAfterExceedingPublicLimit() throws Exception {
        PublicRateLimitFilter filter = new PublicRateLimitFilter(factory, new ObjectMapper(), PRODUCTION);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/public/cep/01310100");
        request.addHeader("X-Forwarded-For", "203.0.113.10");

        assertAllowed(filter, request, 120);
        assertBlocked(filter, request);
    }

    @Test
    void blocksLoginAfterExceedingAuthLimit() throws Exception {
        PublicRateLimitFilter filter = new PublicRateLimitFilter(factory, new ObjectMapper(), PRODUCTION);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        request.addHeader("X-Forwarded-For", "203.0.113.20");

        assertAllowed(filter, request, 20);
        assertBlocked(filter, request);
    }

    @Test
    void blocksSamePhoneEvenFromDifferentAddresses() throws Exception {
        PublicRateLimitFilter filter = new PublicRateLimitFilter(factory, new ObjectMapper(), PRODUCTION);
        for (int i = 0; i < 10; i++) {
            assertAllowed(filter, phoneRequest("198.51.100." + i), 1);
        }
        assertBlocked(filter, phoneRequest("198.51.100.99"));
    }

    @Test
    void honoursConfiguredLimits() throws Exception {
        PublicRateLimitFilter filter = new PublicRateLimitFilter(factory, new ObjectMapper(),
                new PublicRateLimitFilter.Limits(120, 3, 10));
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/change-password");
        request.addHeader("X-Forwarded-For", "203.0.113.30");

        assertAllowed(filter, request, 3);
        assertBlocked(filter, request);
    }

    @Test
    void rejectsNonPositiveLimits() {
        assertThatThrownBy(() -> new PublicRateLimitFilter.Limits(120, 0, 10))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void ignoresNonPublicPaths() throws Exception {
        PublicRateLimitFilter filter = new PublicRateLimitFilter(
                mock(ProblemDetailFactory.class), new ObjectMapper(), PRODUCTION);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/stores");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, chain);
        verify(chain).doFilter(eq(request), eq(response));
    }

    private static MockHttpServletRequest phoneRequest(String ip) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/public/stores/loja/loyalty");
        request.addHeader("X-Forwarded-For", ip);
        request.setParameter("phone", "(11) 99999-0000");
        return request;
    }

    private void assertAllowed(PublicRateLimitFilter filter, MockHttpServletRequest request, int times)
            throws Exception {
        for (int i = 0; i < times; i++) {
            MockHttpServletResponse ok = new MockHttpServletResponse();
            filter.doFilter(request, ok, chain);
            assertThat(ok.getStatus()).isEqualTo(200);
        }
    }

    private void assertBlocked(PublicRateLimitFilter filter, MockHttpServletRequest request) throws Exception {
        MockHttpServletResponse blocked = new MockHttpServletResponse();
        filter.doFilter(request, blocked, chain);
        assertThat(blocked.getStatus()).isEqualTo(429);
        assertThat(blocked.getContentAsString()).contains(ErrorCode.TOO_MANY_REQUESTS.name());
    }
}
