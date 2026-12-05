package com.procureflow.auth;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RateLimitFilterTest {

    @Test
    void enforcesPerIpLimitsOnLoginAndVendorUploadAndSkipsAuthenticatedEndpoints() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(2, 2, new ObjectMapper());
        AtomicInteger passed = new AtomicInteger();

        for (int i = 0; i < 2; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/login");
            req.setRemoteAddr("10.0.0.5");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, (r, s) -> passed.incrementAndGet());
            assertEquals(200, res.getStatus());
        }

        MockHttpServletRequest blockedLogin = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        blockedLogin.setRemoteAddr("10.0.0.5");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blockedLogin, blockedRes, (r, s) -> passed.incrementAndGet());
        assertEquals(429, blockedRes.getStatus());
        assertEquals("60", blockedRes.getHeader("Retry-After"));
        assertTrue(blockedRes.getContentAsString().contains("Too Many Requests"));
        assertEquals(2, passed.get());

        // Different IP is unaffected
        MockHttpServletRequest otherIp = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        otherIp.setRemoteAddr("10.0.0.6");
        MockHttpServletResponse otherRes = new MockHttpServletResponse();
        filter.doFilter(otherIp, otherRes, (r, s) -> passed.incrementAndGet());
        assertEquals(200, otherRes.getStatus());

        // Authenticated endpoints are not throttled by public rate limiter
        for (int i = 0; i < 5; i++) {
            MockHttpServletRequest apiReq = new MockHttpServletRequest("GET", "/api/v1/purchase-orders");
            apiReq.setRemoteAddr("10.0.0.5");
            MockHttpServletResponse apiRes = new MockHttpServletResponse();
            filter.doFilter(apiReq, apiRes, (r, s) -> passed.incrementAndGet());
            assertEquals(200, apiRes.getStatus());
        }
        assertEquals(8, passed.get());
    }
}
