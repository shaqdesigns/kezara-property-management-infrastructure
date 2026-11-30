package com.kezara.platform.security;

import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

/** Writes the standard error body from servlet filters, where @RestControllerAdvice does not apply. */
final class JsonErrors {
    private JsonErrors() {}

    /** reason and message must be plain constants (no quotes or backslashes). */
    static void write(HttpServletResponse res, int status, String reason, String message) throws IOException {
        res.setStatus(status);
        res.setContentType("application/json");
        res.setCharacterEncoding("UTF-8");
        res.getWriter().write("{\"status\":" + status + ",\"error\":\"" + reason + "\",\"message\":\"" + message + "\"}");
    }
}
