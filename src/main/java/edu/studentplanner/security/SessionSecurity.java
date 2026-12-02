package edu.studentplanner.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class SessionSecurity extends OncePerRequestFilter {
    private final ObjectMapper json;
    private static final Set<String> PUBLIC = Set.of("/api/auth/session", "/api/auth/login", "/api/auth/signup");
    public SessionSecurity(ObjectMapper json) { this.json = json; }
    public static String csrf(HttpSession session) {
        synchronized (session) {
            if (session.getAttribute("csrf") == null) session.setAttribute("csrf", UUID.randomUUID().toString());
            return (String) session.getAttribute("csrf");
        }
    }
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("X-Frame-Options", "DENY");
        response.setHeader("Referrer-Policy", "same-origin");
        response.setHeader("Content-Security-Policy", "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; connect-src 'self'; object-src 'none'; base-uri 'self'; frame-ancestors 'none'; form-action 'self'");
        if (!request.getRequestURI().startsWith("/api/")) { chain.doFilter(request, response); return; }
        response.setHeader("Cache-Control", "no-store");
        HttpSession session = request.getSession(false);
        if (!PUBLIC.contains(request.getRequestURI()) && (session == null || session.getAttribute("user") == null)) {
            reject(response, 401, "Please sign in to continue."); return;
        }
        if (!Set.of("GET", "HEAD", "OPTIONS").contains(request.getMethod())) {
            String supplied = request.getHeader("X-CSRF-Token");
            String expected = session == null ? null : (String) session.getAttribute("csrf");
            if (supplied == null || expected == null || !MessageDigest.isEqual(
                    supplied.getBytes(StandardCharsets.UTF_8), expected.getBytes(StandardCharsets.UTF_8))) {
                reject(response, 403, "Your session has changed. Refresh the page and try again."); return;
            }
        }
        chain.doFilter(request, response);
    }
    private void reject(HttpServletResponse response, int status, String error) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        json.writeValue(response.getOutputStream(), Map.of("error", error));
    }
}
