package com.rootdock.agent.conf;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.web.filter.OncePerRequestFilter;

public class ReferenceIdFilter extends OncePerRequestFilter {
    public static final String REFERENCE_ID = "referenceId";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String referenceId = (String) request.getAttribute(REFERENCE_ID);
        if (referenceId == null) {
            referenceId = UUID.randomUUID().toString();
            request.setAttribute(REFERENCE_ID, referenceId);
        }
        String previous = MDC.get(REFERENCE_ID);
        MDC.put(REFERENCE_ID, referenceId);
        try {
            chain.doFilter(request, response);
        } finally {
            if (previous == null) MDC.remove(REFERENCE_ID);
            else MDC.put(REFERENCE_ID, previous);
        }
    }
}
