package com.kezara.platform.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Every /api/v1/public/** call must carry the frontend's X-Public-Key. Browsers never call the API
 * directly (the Node.js server does), so the key is never exposed to visitors.
 */
public class PublicKeyFilter extends OncePerRequestFilter {

    private final ApiKeyChecker keys;

    public PublicKeyFilter(ApiKeyChecker keys) {
        this.keys = keys;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/v1/public/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!keys.matches(request)) {
            JsonErrors.write(response, 401, "Unauthorized", "Missing or invalid public API key");
            return;
        }
        chain.doFilter(request, response);
    }
}
