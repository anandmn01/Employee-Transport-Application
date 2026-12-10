package com.employee.transport.security;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class GatewayRateLimitFilterTest {

    @Test
    @SuppressWarnings("unchecked")
    void enforcesLimitAndFailsOpenWhenRedisUnavailable() throws Exception {
        ObjectProvider<StringRedisTemplate> provider = mock(ObjectProvider.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(provider.getIfAvailable()).thenReturn(redis);

        GatewayRateLimitFilter filter = new GatewayRateLimitFilter(provider, true, 2, 100);

        when(redis.execute(any(RedisScript.class), anyList(), any()))
                .thenReturn(1L, 3L);

        MockHttpServletRequest req1 = new MockHttpServletRequest("POST", "/api/auth/login");
        MockHttpServletResponse res1 = new MockHttpServletResponse();
        filter.doFilter(req1, res1, new MockFilterChain());
        assertEquals(200, res1.getStatus());
        assertEquals("2", res1.getHeader("X-RateLimit-Limit"));
        assertEquals("1", res1.getHeader("X-RateLimit-Remaining"));

        MockHttpServletRequest req2 = new MockHttpServletRequest("POST", "/api/auth/login");
        MockHttpServletResponse res2 = new MockHttpServletResponse();
        filter.doFilter(req2, res2, new MockFilterChain());
        assertEquals(429, res2.getStatus());
        assertTrue(res2.getContentAsString().contains("Rate limit exceeded"));

        when(redis.execute(any(RedisScript.class), anyList(), any()))
                .thenThrow(new RuntimeException("Redis down"));
        MockHttpServletRequest req3 = new MockHttpServletRequest("POST", "/api/auth/login");
        MockHttpServletResponse res3 = new MockHttpServletResponse();
        filter.doFilter(req3, res3, new MockFilterChain());
        assertEquals(200, res3.getStatus());
    }
}
