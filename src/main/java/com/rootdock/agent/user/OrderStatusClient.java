package com.rootdock.agent.user;

import java.net.URI;
import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.json.JsonMapper;

@Component
public class OrderStatusClient {
    private static final Logger log = LoggerFactory.getLogger(OrderStatusClient.class);
    private final String baseUrl;
    private final String token;
    private final HttpClient client;
    private final JsonMapper json = JsonMapper.builder().build();

    @Autowired
    public OrderStatusClient(@Value("${orders.api-base-url:http://localhost:8080}") String baseUrl,
                             @Value("${orders.api-token:}") String token) {
        this(baseUrl, token, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
    }

    OrderStatusClient(String baseUrl, String token, HttpClient client) {
        this.baseUrl = baseUrl;
        this.token = token;
        this.client = client;
    }

    public boolean isConfigured() { return !token.isBlank(); }

    public String getStatus(String orderNumber) throws Exception {
        try {
            URI uri = UriComponentsBuilder.fromUriString(baseUrl).pathSegment("api", "store", "v1", "orders", "{orderNumber}")
                    .encode().buildAndExpand(orderNumber).toUri();
            var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10))
                    .header("Authorization", "Bearer " + token).header("Accept", "application/json").GET().build();
            var response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.error("Order status request failed for order {}: HTTP {}", orderNumber, response.statusCode());
                throw new IllegalStateException("Order service returned HTTP " + response.statusCode());
            }
            var body = json.readValue(response.body(), OrderStatusResponse.class);
            if (body == null || body.status() == null || body.status().isBlank()) {
                log.error("Order status response has no status for order {}", orderNumber);
                throw new IllegalStateException("Order service returned an empty status");
            }
            return body.status();
        } catch (IOException ex) {
            log.error("Order status request failed for order {}: {}", orderNumber, ex.getClass().getSimpleName());
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.warn("Order status request interrupted for order {}", orderNumber);
            throw ex;
        } catch (tools.jackson.core.JacksonException ex) {
            log.error("Order status response is invalid JSON for order {}", orderNumber);
            throw ex;
        } catch (IllegalArgumentException ex) {
            log.error("Invalid order status request configuration for order {}", orderNumber);
            throw ex;
        }
    }

    private record OrderStatusResponse(String status) {}
}
