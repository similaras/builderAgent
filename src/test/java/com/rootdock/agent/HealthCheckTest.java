package com.rootdock.agent;

import com.rootdock.agent.conf.SecurityConfiguration;
import com.rootdock.agent.security.CustomerJwtVerifier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(classes = HealthCheckTest.TestConfig.class,
        properties = {"spring.datasource.url=jdbc:h2:mem:health_test;DB_CLOSE_DELAY=-1;INIT=CREATE SCHEMA IF NOT EXISTS core",
                "spring.datasource.username=sa", "spring.datasource.password=", "spring.datasource.hikari.schema=CORE",
                "spring.liquibase.enabled=false"})
class HealthCheckTest {
    @Configuration
    @EnableAutoConfiguration
    @Import(SecurityConfiguration.class)
    static class TestConfig {
        @Bean CustomerJwtVerifier verifier() { return mock(CustomerJwtVerifier.class); }
    }

    @Autowired WebApplicationContext context;

    @Test void exposesHealthWithoutExposingOtherActuatorEndpoints() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(context.getBean(FilterChainProxy.class)).build();
        mvc.perform(get("/actuator/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
    }
}
