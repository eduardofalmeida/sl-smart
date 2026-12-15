package com.slsmart.shared.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ProblemDetailFactory;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Rate limit in-memory por IP nas superfícies públicas (checkout, CEP, cardápio)
 * e no login — complementa o limit_req do Nginx.
 */
@Component
public class PublicRateLimitFilter extends OncePerRequestFilter {

    private static final int PUBLIC_LIMIT = 120;
    private static final int AUTH_LIMIT = 20;
    private static final int PHONE_LIMIT = 10;
    private static final int MAX_WINDOWS = 2000;
    private static final long WINDOW_MS = 60_000L;

    private final ProblemDetailFactory problems;
    private final ObjectMapper objectMapper;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    public PublicRateLimitFilter(ProblemDetailFactory problems, ObjectMapper objectMapper) {
        this.problems = problems;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path == null || !(path.startsWith("/api/v1/public/")
                || path.equals("/api/v1/auth/login")
                || path.equals("/api/v1/auth/change-password"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        int limit = path != null && path.startsWith("/api/v1/auth/") ? AUTH_LIMIT : PUBLIC_LIMIT;
        String ip = clientIp(request);
        long now = System.currentTimeMillis();
        evict(now);
        if (!allow(ip + "|" + bucket(path), limit, now)) {
            reject(request, response);
            return;
        }
        String phone = request.getParameter("phone");
        if (phone != null && path != null && (path.contains("/orders") || path.contains("/loyalty"))) {
            String digits = phone.replaceAll("\\D", "");
            if (digits.length() >= 8 && !allow("phone|" + digits, PHONE_LIMIT, now)) {
                reject(request, response);
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private boolean allow(String key, int limit, long now) {
        Window window = windows.compute(key, (ignored, current) -> {
            if (current == null || now - current.startedAt >= WINDOW_MS) {
                return new Window(now);
            }
            return current;
        });
        return window.count.incrementAndGet() <= limit;
    }

    private void evict(long now) {
        if (windows.size() <= MAX_WINDOWS) {
            return;
        }
        windows.entrySet().removeIf(entry -> now - entry.getValue().startedAt >= WINDOW_MS);
    }

    private void reject(HttpServletRequest request, HttpServletResponse response) throws IOException {
        ProblemDetail problem = problems.create(ErrorCode.TOO_MANY_REQUESTS,
                "Muitas requisições. Tente novamente em instantes.", List.of(), request);
        response.setStatus(ErrorCode.TOO_MANY_REQUESTS.status().value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), problem);
    }

    private static String bucket(String path) {
        if (path == null) {
            return "other";
        }
        if (path.startsWith("/api/v1/auth/")) {
            return "auth";
        }
        if (path.contains("/checkout")) {
            return "checkout";
        }
        if (path.contains("/cep/")) {
            return "cep";
        }
        return "public";
    }

    private static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        String real = request.getHeader("X-Real-IP");
        if (real != null && !real.isBlank()) {
            return real.trim();
        }
        return request.getRemoteAddr() == null ? "unknown" : request.getRemoteAddr();
    }

    private static final class Window {
        private final long startedAt;
        private final AtomicInteger count = new AtomicInteger();

        private Window(long startedAt) {
            this.startedAt = startedAt;
        }
    }
}
