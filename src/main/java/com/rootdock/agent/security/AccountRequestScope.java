package com.rootdock.agent.security;

import java.util.UUID;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.RequestScope;

@Component
@RequestScope
public class AccountRequestScope {
    public UUID getAccountId() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof CustomerPrincipal principal)) {
            throw new IllegalStateException("Authenticated customer is required");
        }
        return principal.accountId();
    }
}
