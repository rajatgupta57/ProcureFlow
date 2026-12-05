package com.procureflow.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Lightweight per-IP sliding-window rate limiter for public authentication
 * and tokenized vendor-upload endpoints.
 */
public class RateLimitFilter extends OncePerRequestFilter {
    private static final long WINDOW_MILLIS = 60_000L;

    private final int loginMaxPerMinute;
    private final int vendorUploadMaxPerMinute;
    private final ObjectMapper mapper;
    private final ConcurrentHashMap<String, Deque<Long>> buckets = new ConcurrentHashMap<>();

    public RateLimitFilter(int loginMaxPerMinute, int vendorUploadMaxPerMinute, ObjectMapper mapper) {
        this.loginMaxPerMinute = Math.max(1, loginMaxPerMinute);
        this.vendorUploadMaxPerMinute = Math.max(1, vendorUploadMaxPerMinute);
        this.mapper = mapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String uri = request.getRequestURI();
        String method = request.getMethod();
        int limit = resolveLimit(method, uri);
        if (limit <= 0) {
            filterChain.doFilter(request, response);
            return;
        }

        String bucketKey = bucketPrefix(uri) + ":" + clientKey(request);
        long now = System.currentTimeMillis();
        if (!allowRequest(bucketKey, limit, now)) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader(HttpHeaders.RETRY_AFTER, "60");
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            mapper.writeValue(response.getOutputStream(), Map.of(
                    "status", 429,
                    "error", "Too Many Requests",
                    "message", "Too many requests. Please wait a minute before trying again."));
            return;
        }

        filterChain.doFilter(request, response);
    }

    public void reset() {
        buckets.clear();
    }

    private int resolveLimit(String method, String uri) {
        if ("POST".equalsIgnoreCase(method) && "/api/v1/auth/login".equals(uri)) {
            return loginMaxPerMinute;
        }
        if (uri != null && uri.startsWith("/api/v1/vendor-upload/")) {
            return vendorUploadMaxPerMinute;
        }
        return 0;
    }

    private String bucketPrefix(String uri) {
        return uri.startsWith("/api/v1/auth/") ? "login" : "vendor-upload";
    }

    private String clientKey(HttpServletRequest request) {
        String addr = request.getRemoteAddr();
        return addr == null || addr.isBlank() ? "unknown" : addr;
    }

    private boolean allowRequest(String key, int limit, long now) {
        Deque<Long> timestamps = buckets.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            long cutoff = now - WINDOW_MILLIS;
            while (!timestamps.isEmpty() && timestamps.peekFirst() <= cutoff) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= limit) {
                return false;
            }
            timestamps.addLast(now);
            return true;
        }
    }
}
