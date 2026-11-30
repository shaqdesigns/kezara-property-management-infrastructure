package com.kezara.platform.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * In-memory sliding-window limiter per client IP. Fine for one API instance; if you run several
 * instances behind a load balancer, move this to the gateway or Redis (see the implementation guide).
 *
 * Client IP: the Node.js frontend forwards the visitor's address in X-Client-IP. It is trusted only when the
 * request also carries the correct X-Public-Key; otherwise the socket address is used.
 */
public class RateLimitFilter extends OncePerRequestFilter {

    private record Rule(String name, int max, Duration window) {}

    private static final Rule LOGIN = new Rule("login", 10, Duration.ofMinutes(15));
    private static final Rule FORM = new Rule("form", 20, Duration.ofHours(1));
    private static final Rule TRACK = new Rule("track", 60, Duration.ofHours(1));
    private static final long LONGEST_WINDOW_MS = Duration.ofHours(1).toMillis();

    private final ApiKeyChecker keys;
    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();
    private final AtomicLong calls = new AtomicLong();

    public RateLimitFilter(ApiKeyChecker keys) {
        this.keys = keys;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Rule rule = ruleFor(request);
        if (rule != null && !allow(rule, clientIp(request))) {
            response.setHeader("Retry-After", String.valueOf(rule.window().toSeconds()));
            JsonErrors.write(response, 429, "Too Many Requests", "Too many attempts. Please wait a while and try again.");
            return;
        }
        chain.doFilter(request, response);
    }

    private static Rule ruleFor(HttpServletRequest request) {
        String path = request.getRequestURI();
        String method = request.getMethod();
        if ("POST".equals(method) && ("/api/v1/auth/login".equals(path)
                || "/api/v1/auth/set-password".equals(path)
                || "/api/v1/auth/forgot-password".equals(path))) {
            return LOGIN;
        }
        if (path.startsWith("/api/v1/public/")) return "POST".equals(method) ? FORM : TRACK;
        return null;
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Client-IP");
        if (forwarded != null && !forwarded.isBlank() && keys.matches(request)) {
            return forwarded.length() > 45 ? forwarded.substring(0, 45) : forwarded;
        }
        return request.getRemoteAddr();
    }

    private boolean allow(Rule rule, String ip) {
        long now = System.currentTimeMillis();
        Deque<Long> window = hits.computeIfAbsent(rule.name() + "|" + ip, k -> new ArrayDeque<>());
        boolean allowed;
        synchronized (window) {
            long cutoff = now - rule.window().toMillis();
            while (!window.isEmpty() && window.peekFirst() < cutoff) {
                window.pollFirst();
            }
            allowed = window.size() < rule.max();
            if (allowed) {
                window.addLast(now);
            }
        }
        if (calls.incrementAndGet() % 500 == 0) {
            sweep(now);
        }
        return allowed;
    }

    /** Drops idle entries so the map cannot grow without bound. */
    private void sweep(long now) {
        hits.entrySet().removeIf(e -> {
            synchronized (e.getValue()) {
                Long last = e.getValue().peekLast();
                return last == null || last < now - LONGEST_WINDOW_MS;
            }
        });
    }
}
