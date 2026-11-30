package com.rootdock.agent.security;

import io.jsonwebtoken.JwsHeader;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.LocatorAdapter;
import io.jsonwebtoken.security.Keys;
import java.security.Key;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Component;

@Component
public class CustomerJwtVerifier {
    private final Map<String, SecretKey> keys;

    public CustomerJwtVerifier(CustomerJwtProperties properties) {
        if (properties.keys() == null || properties.currentKid() == null || properties.currentKid().isBlank()) {
            throw new IllegalStateException("Customer JWT keys and current kid must be configured");
        }
        var parsed = new java.util.HashMap<String, SecretKey>();
        properties.keys().forEach((kid, value) -> {
            if (value == null || value.isBlank()) return;
            byte[] bytes;
            try { bytes = Base64.getDecoder().decode(value); }
            catch (IllegalArgumentException ex) { throw new IllegalStateException("Invalid Base64 customer JWT key", ex); }
            if (bytes.length < 32) throw new IllegalStateException("Customer JWT keys must be at least 256 bits");
            parsed.put(kid, Keys.hmacShaKeyFor(bytes));
        });
        if (!parsed.containsKey(properties.currentKid())) throw new IllegalStateException("Current customer JWT key is missing");
        keys = Map.copyOf(parsed);
    }

    public CustomerPrincipal verify(String token) {
        var claims = Jwts.parser().keyLocator(new LocatorAdapter<Key>() {
            @Override protected Key locate(JwsHeader header) {
                if (!"HS256".equals(header.getAlgorithm())) throw new IllegalArgumentException("Invalid JWT algorithm");
                SecretKey key = keys.get(header.getKeyId());
                if (key == null) throw new IllegalArgumentException("Unknown JWT key");
                return key;
            }
        }).build().parseSignedClaims(token).getPayload();
        if (!"CUSTOMER".equals(claims.get("principalFamily", String.class))
                || !"ACCESS".equals(claims.get("typ", String.class))
                || !"eshop-platform".equals(claims.getIssuer()) || claims.getExpiration() == null) {
            throw new IllegalArgumentException("Invalid customer access token");
        }
        UUID userId = UUID.fromString(claims.getSubject());
        UUID accountId = UUID.fromString(claims.get("accountId", String.class));
        Object rawRoles = claims.get("roles");
        if (rawRoles != null && (!(rawRoles instanceof List<?> list) || list.stream().anyMatch(value -> !(value instanceof String)))) {
            throw new IllegalArgumentException("Invalid roles");
        }
        List<String> roles = rawRoles == null ? List.of() : ((List<?>) rawRoles).stream().map(String.class::cast).toList();
        return new CustomerPrincipal(userId, accountId, roles);
    }
}
