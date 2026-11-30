package com.kezara.platform.security;

import jakarta.servlet.http.HttpServletRequest;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Checks the shared secret the Node.js frontend sends in the X-Public-Key header. */
public class ApiKeyChecker {

    public static final String HEADER = "X-Public-Key";

    private final byte[] expected;

    public ApiKeyChecker(String key) {
        this.expected = key.getBytes(StandardCharsets.UTF_8);
    }

    public boolean matches(HttpServletRequest request) {
        String supplied = request.getHeader(HEADER);
        return supplied != null && MessageDigest.isEqual(expected, supplied.getBytes(StandardCharsets.UTF_8));
    }
}
