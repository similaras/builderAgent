package com.rootdock.agent;

import com.rootdock.agent.conf.ApiErrors;
import com.rootdock.agent.conf.ReferenceIdFilter;
import com.rootdock.agent.security.CustomerJwtFilter;
import com.rootdock.agent.security.CustomerJwtVerifier;
import com.rootdock.agent.security.CustomerPrincipal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RequestLoggingTest {
    @Test void logsVerifiedUserAndSameReferenceIdAsErrorAndCleansContext() throws Exception {
        var userId = UUID.randomUUID();
        var verifier = mock(CustomerJwtVerifier.class);
        when(verifier.verify("valid")).thenReturn(new CustomerPrincipal(userId, UUID.randomUUID(), List.of()));
        var request = new MockHttpServletRequest("GET", "/api/v1/test");
        request.addHeader("Authorization", "Bearer valid");
        var response = new MockHttpServletResponse();
        try {
            new ReferenceIdFilter().doFilter(request, response, (req, res) ->
                    new CustomerJwtFilter(verifier).doFilter(req, res, (innerReq, innerRes) -> {
                        assertEquals(userId.toString(), MDC.get("userId"));
                        var error = ApiErrors.error(request, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Invalid", List.of(), null, null);
                        assertEquals(error.referenceId(), MDC.get("referenceId"));
                    }));
            assertNull(MDC.get("userId"));
            assertNull(MDC.get("referenceId"));
        } finally {
            SecurityContextHolder.clearContext();
            MDC.clear();
        }
    }
}
