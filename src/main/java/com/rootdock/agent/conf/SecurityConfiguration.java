package com.rootdock.agent.conf;

import tools.jackson.databind.json.JsonMapper;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import com.rootdock.agent.security.CustomerJwtFilter;
import com.rootdock.agent.security.CustomerJwtProperties;
import com.rootdock.agent.security.CustomerJwtVerifier;
import jakarta.servlet.DispatcherType;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableConfigurationProperties(CustomerJwtProperties.class)
public class SecurityConfiguration {
    @Bean SecurityFilterChain securityFilterChain(HttpSecurity http, CustomerJwtVerifier verifier) throws Exception {
        return http.csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers("/actuator/health", "/actuator/health/readiness").permitAll()
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/**", "/v3/api-docs.yaml").permitAll()
                        .requestMatchers("/api/v1/**", "/api/admin/v1/**").authenticated().anyRequest().denyAll())
                .exceptionHandling(errors -> errors.authenticationEntryPoint((request, response, ex) -> {
                    response.setHeader("WWW-Authenticate", "Bearer");
                    response.setStatus(401);
                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    JsonMapper.builder().build().writeValue(response.getOutputStream(), ApiErrors.error(request, HttpStatus.UNAUTHORIZED,
                            "UNAUTHORIZED", "Authentication required", List.of(), null, null));
                }))
                .addFilterBefore(new ReferenceIdFilter(), UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(new CustomerJwtFilter(verifier), UsernamePasswordAuthenticationFilter.class)
                .build();
    }
}
