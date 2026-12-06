package com.rootdock.agent.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.security.SignatureException;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class CustomerJwtFilter extends OncePerRequestFilter {
    private static final Logger log = LoggerFactory.getLogger(CustomerJwtFilter.class);
    private final CustomerJwtVerifier verifier;
    public CustomerJwtFilter(CustomerJwtVerifier verifier) { this.verifier = verifier; }

    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String previousUserId = MDC.get("userId");
        try {
            String header = request.getHeader("Authorization");
            if (header != null && header.startsWith("Bearer ")) {
                try {
                    CustomerPrincipal principal = verifier.verify(header.substring(7));
                    MDC.put("userId", principal.userId().toString());
                    SecurityContextHolder.getContext().setAuthentication(
                            new UsernamePasswordAuthenticationToken(principal, null, java.util.List.of()));
                } catch (RuntimeException exception) {
                    SecurityContextHolder.clearContext();
                    log.warn("Customer JWT authentication failed: {}", failureReason(exception));
                }
            } else if (request.getRequestURI().startsWith("/api/v1/")) {
                log.warn("Customer JWT authentication failed: {}",
                        header == null ? "Authorization header missing" : "expected Bearer authorization scheme");
            }
            chain.doFilter(request, response);
        } finally {
            if (previousUserId == null) MDC.remove("userId");
            else MDC.put("userId", previousUserId);
        }
    }

    private static String failureReason(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof ExpiredJwtException) return "token expired";
            if (cause instanceof SignatureException) return "signature verification failed";
            if (cause instanceof MalformedJwtException) return "malformed token";
            if (cause instanceof IllegalArgumentException) {
                String message = cause.getMessage();
                if ("Unknown JWT key".equals(message)) return "unknown key id";
                if ("Invalid JWT algorithm".equals(message)) return "unsupported algorithm";
                if ("Invalid customer access token".equals(message)) return "invalid token type, principal family, issuer or missing expiration";
                if ("Invalid roles".equals(message)) return "invalid roles claim";
            }
        }
        return "invalid token or claims";
    }
}
