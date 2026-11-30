package com.rootdock.agent.security;

import java.util.List;
import java.util.UUID;

public record CustomerPrincipal(UUID userId, UUID accountId, List<String> roles) {}
