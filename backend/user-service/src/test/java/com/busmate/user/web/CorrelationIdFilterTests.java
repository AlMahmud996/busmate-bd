package com.busmate.user.web;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.FilterChain;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class CorrelationIdFilterTests {

    private static final String GOOD_ID = "6c1e2f40-8b53-4a77-b1d2-0a9e6f3c11aa";

    private final CorrelationIdFilter filter = new CorrelationIdFilter();

    @Test
    void createsAnIdWhenTheRequestHasNone() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(new MockHttpServletRequest(), response, new MockFilterChain());

        String id = response.getHeader(CorrelationIdFilter.HEADER);
        assertThat(id).isNotNull();
        assertThat(UUID.fromString(id).toString()).isEqualTo(id);
    }

    @Test
    void keepsAValidIdFromTheRequest() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(CorrelationIdFilter.HEADER, GOOD_ID);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getHeader(CorrelationIdFilter.HEADER)).isEqualTo(GOOD_ID);
    }

    @Test
    void replacesAnIdThatCouldForgeALogLine() throws Exception {
        String bad = "abcdefgh\nFAKE LOG LINE";
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(CorrelationIdFilter.HEADER, bad);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        String id = response.getHeader(CorrelationIdFilter.HEADER);
        assertThat(id).isNotEqualTo(bad);
        assertThat(UUID.fromString(id).toString()).isEqualTo(id);
    }

    @Test
    void putsTheIdInTheLogContextOnlyDuringTheRequest() throws Exception {
        String[] seen = new String[1];
        FilterChain chain = (req, res) -> seen[0] = MDC.get(CorrelationIdFilter.MDC_KEY);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(CorrelationIdFilter.HEADER, GOOD_ID);

        filter.doFilter(request, new MockHttpServletResponse(), chain);

        assertThat(seen[0]).isEqualTo(GOOD_ID);
        assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).isNull();
    }
}
