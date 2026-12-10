package com.aigateway.controlplane.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;

public class AdminAuthFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(AdminAuthFilter.class);
    private static final String BEARER_PREFIX = "Bearer ";

    private final boolean enabled;
    private final List<byte[]> acceptedHashes;
    private final AtomicLong lastWarningMillis = new AtomicLong();

    public AdminAuthFilter(AdminAuthProperties properties) {
        this.enabled = properties.enabled();
        this.acceptedHashes = properties.hashes().stream()
                .map(String::trim)
                .filter(hash -> !hash.isEmpty())
                .map(hash -> hash.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8))
                .toList();
        if (enabled && acceptedHashes.isEmpty()) {
            throw new IllegalStateException(
                    "admin.auth.hashes must contain at least one SHA-256 hash when admin.auth.enabled is true");
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return !enabled || !(path.equals("/admin") || path.startsWith("/admin/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String token = bearerToken(request.getHeader(HttpHeaders.AUTHORIZATION));
        if (token != null && matches(token)) {
            chain.doFilter(request, response);
            return;
        }

        long now = System.currentTimeMillis();
        long previous = lastWarningMillis.get();
        if (now - previous > 10_000 && lastWarningMillis.compareAndSet(previous, now)) {
            log.warn("rejected admin request path={} remote={}", request.getRequestURI(), request.getRemoteAddr());
        }

        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"error\":\"unauthorized\",\"message\":\"A valid admin token is required\"}");
    }

    private boolean matches(String token) {
        byte[] provided = ApiKeyGenerator.hash(token).getBytes(StandardCharsets.UTF_8);
        boolean matched = false;
        for (byte[] accepted : acceptedHashes) {
            matched |= MessageDigest.isEqual(provided, accepted);
        }
        return matched;
    }

    private static String bearerToken(String header) {
        if (header == null) {
            return null;
        }
        String trimmed = header.trim();
        if (trimmed.length() <= BEARER_PREFIX.length()
                || !trimmed.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            return null;
        }
        String token = trimmed.substring(BEARER_PREFIX.length()).trim();
        return token.isEmpty() ? null : token;
    }
}
