package com.rootdock.agent.security;

import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("security.jwt.customer.access")
public record CustomerJwtProperties(String currentKid, Map<String, String> keys) {}
