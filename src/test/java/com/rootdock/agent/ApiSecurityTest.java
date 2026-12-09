package com.rootdock.agent;

import com.rootdock.agent.version.VersionController;
import com.rootdock.agent.version.VersionService;

import com.rootdock.agent.project.ProjectService;
import com.rootdock.agent.user.UserTokenBalanceService;

import com.rootdock.agent.conf.SecurityConfiguration;
import com.rootdock.agent.jobs.JobBuilderService;
import com.rootdock.agent.security.CustomerJwtVerifier;
import com.rootdock.agent.security.UserRequestScope;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.MapPropertySource;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ApiSecurityTest {
    @Configuration
    @EnableWebMvc
    @EnableWebSecurity
    @Import({SecurityConfiguration.class, CustomerJwtVerifier.class, UserRequestScope.class})
    static class TestConfiguration {
        @Bean JobBuilderService jobs() { return mock(JobBuilderService.class); }
        @Bean VersionService versions() { return mock(VersionService.class); }
        @Bean ProjectService projects() { return mock(ProjectService.class); }
        @Bean VersionController controller(JobBuilderService jobs, VersionService versions, UserRequestScope user, ProjectService projects) { return new VersionController(jobs, versions, user, projects, mock(UserTokenBalanceService.class)); }
    }

    @Test void requiresVerifiedBearerTokenForApi() throws Exception {
        byte[] keyBytes = new byte[32];
        try (var context = new AnnotationConfigWebApplicationContext()) {
            context.setServletContext(new MockServletContext());
            context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test", java.util.Map.of(
                    "security.jwt.customer.access.current-kid", "c1",
                    "security.jwt.customer.access.keys.c1", Base64.getEncoder().encodeToString(keyBytes))));
            context.register(TestConfiguration.class);
            context.refresh();
            var mvc = MockMvcBuilders.webAppContextSetup(context)
                    .addFilters(context.getBean(FilterChainProxy.class)).build();
            String path = "/api/v1/jobs/" + UUID.randomUUID();
            mvc.perform(get(path)).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                    .andExpect(jsonPath("$.referenceId").isNotEmpty());
            mvc.perform(get(path).header("Authorization", "Bearer invalid")).andExpect(status().isUnauthorized());
            mvc.perform(get("/api/admin/v1/jobs")).andExpect(status().isUnauthorized());
            mvc.perform(get("/api/admin/v1/jobs").header("Authorization", "Bearer invalid"))
                    .andExpect(status().isUnauthorized());
            mvc.perform(get("/error").with(request -> {
                request.setDispatcherType(jakarta.servlet.DispatcherType.ERROR);
                return request;
            })).andExpect(status().isNotFound());
            mvc.perform(get("/error")).andExpect(status().isUnauthorized());
            UUID userId = UUID.randomUUID();
            String token = Jwts.builder().header().keyId("c1").and().issuer("eshop-platform")
                    .subject(userId.toString()).claim("accountId", UUID.randomUUID().toString())
                    .claim("principalFamily", "CUSTOMER").claim("typ", "ACCESS")
                    .expiration(Date.from(Instant.now().plusSeconds(60)))
                    .signWith(Keys.hmacShaKeyFor(keyBytes), Jwts.SIG.HS256).compact();
            mvc.perform(get("/api/jobs/" + UUID.randomUUID()).header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/admin/v1/versions/projects").header("Authorization", "Bearer " + token))
                    .andExpect(status().isNotFound());
            mvc.perform(get("/api/admin/v1/jobs").header("Authorization", "Bearer " + token))
                    .andExpect(status().isNotFound());
            mvc.perform(get("/api/admin/v1/balance/users").header("Authorization", "Bearer " + token))
                    .andExpect(status().isNotFound());
            mvc.perform(put("/api/admin/v1/balance/users/target").header("Authorization", "Bearer " + token)
                    .contentType("application/json").content("{\"balance\":10}"))
                    .andExpect(status().isNotFound());
            mvc.perform(post("/api/v1/versions/create").header("Authorization", "Bearer " + token)
                    .contentType("application/json").content("{}"))
                    .andExpect(status().isBadRequest());
            
            when(context.getBean(ProjectService.class).initiate(userId.toString(), "mysite", "Mano svetainė", "project1"))
                    .thenReturn(new VersionService.InitiatedVersion(userId.toString(), "project1", "v1", "mysite", "Mano svetainė"));
            mvc.perform(post("/api/v1/versions/initiate").header("Authorization", "Bearer " + token)
                    .contentType("application/json").content("{\"projectSlug\":\"mysite\",\"projectName\":\"Mano svetainė\",\"cloneFrom\":\"project1\"}"))
                    .andExpect(status().isCreated());
            UUID otherUserId = UUID.randomUUID();
            String otherToken = Jwts.builder().header().keyId("c1").and().issuer("eshop-platform")
                    .subject(otherUserId.toString()).claim("accountId", UUID.randomUUID().toString())
                    .claim("principalFamily", "CUSTOMER").claim("typ", "ACCESS")
                    .expiration(Date.from(Instant.now().plusSeconds(60)))
                    .signWith(Keys.hmacShaKeyFor(keyBytes), Jwts.SIG.HS256).compact();
            mvc.perform(post("/api/v1/versions/initiate").header("Authorization", "Bearer " + otherToken)
                    .contentType("application/json").content("{\"projectSlug\":\"mysite\",\"userId\":\"" + userId + "\",\"projectName\":\"Mano svetainė\",\"cloneFrom\":\"project1\"}"))
                    .andExpect(status().isCreated());
            verify(context.getBean(ProjectService.class)).initiate(otherUserId.toString(), "mysite", "Mano svetainė", "project1");
        }
    }
}
