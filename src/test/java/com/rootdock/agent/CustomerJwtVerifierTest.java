package com.rootdock.agent;

import com.rootdock.agent.security.CustomerJwtProperties;
import com.rootdock.agent.security.CustomerJwtVerifier;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;
import com.rootdock.agent.security.CustomerJwtFilter;
import com.rootdock.agent.security.AccountRequestScope;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.junit.jupiter.api.Assertions.*;

class CustomerJwtVerifierTest {
    private final UUID userId = UUID.randomUUID();
    private final UUID accountId = UUID.randomUUID();
    private final SecretKey key = Keys.hmacShaKeyFor(new byte[32]);
    private final CustomerJwtVerifier verifier = new CustomerJwtVerifier(new CustomerJwtProperties("c1",
            Map.of("c1", Base64.getEncoder().encodeToString(key.getEncoded()))));

    private String token(String kid, String family, String type, Instant expiration, SecretKey signingKey) {
        var builder = Jwts.builder().header().keyId(kid).and().issuer("eshop-platform")
                .subject(userId.toString()).claim("accountId", accountId.toString())
                .claim("principalFamily", family).claim("typ", type).claim("roles", List.of("CUSTOMER"));
        if (expiration != null) builder.expiration(Date.from(expiration));
        return builder.signWith(signingKey, Jwts.SIG.HS256).compact();
    }

    @Test void verifiesCustomerAccessTokenAndExposesClaims() {
        var result = verifier.verify(token("c1", "CUSTOMER", "ACCESS", Instant.now().plusSeconds(60), key));
        assertEquals(userId, result.userId());
        assertEquals(accountId, result.accountId());
        assertEquals(List.of("CUSTOMER"), result.roles());
    }

    @Test void rejectsInvalidTokenTypesKeysAndExpiration() {
        var validUntil = Instant.now().plusSeconds(60);
        assertThrows(RuntimeException.class, () -> verifier.verify(token("other", "CUSTOMER", "ACCESS", validUntil, key)));
        assertThrows(RuntimeException.class, () -> verifier.verify(token("c1", "CUSTOMER", "REFRESH", validUntil, key)));
        assertThrows(RuntimeException.class, () -> verifier.verify(token("c1", "USER", "ACCESS", validUntil, key)));
        assertThrows(RuntimeException.class, () -> verifier.verify(token("c1", "CUSTOMER", "ACCESS", Instant.now().minusSeconds(1), key)));
        assertThrows(RuntimeException.class, () -> verifier.verify(token("c1", "CUSTOMER", "ACCESS", null, key)));
        var otherKey = Keys.hmacShaKeyFor(new byte[] {1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1});
        assertThrows(RuntimeException.class, () -> verifier.verify(token("c1", "CUSTOMER", "ACCESS", validUntil, otherKey)));
    }

    @Test void rejectsMissingOrWeakConfiguredKeys() {
        assertThrows(IllegalStateException.class, () -> new CustomerJwtVerifier(new CustomerJwtProperties("c1", Map.of())));
        assertThrows(IllegalStateException.class, () -> new CustomerJwtVerifier(new CustomerJwtProperties("c1", Map.of("c1", "YWJj"))));
    }

    @Test void filterSetsVerifiedPrincipalAndRequestClaims() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/v1/jobs/123");
        request.addHeader("Authorization", "Bearer " + token("c1", "CUSTOMER", "ACCESS", Instant.now().plusSeconds(60), key));
        try {
            new CustomerJwtFilter(verifier).doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
            assertEquals(accountId, new AccountRequestScope().getAccountId());
            assertEquals(userId, ((com.rootdock.agent.security.CustomerPrincipal)
                    SecurityContextHolder.getContext().getAuthentication().getPrincipal()).userId());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test void invalidTokenDoesNotAuthenticate() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/v1/jobs/123");
        request.addHeader("Authorization", "Bearer invalid");
        try {
            new CustomerJwtFilter(verifier).doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
            assertNull(SecurityContextHolder.getContext().getAuthentication());
            assertNull(request.getAttribute("userId"));
            assertThrows(IllegalStateException.class, () -> new AccountRequestScope().getAccountId());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
