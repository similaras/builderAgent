package com.rootdock.agent.user;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OrderStatusClientTest {
    @Test void sendsBearerAndEncodesOrderNumber() throws Exception {
        var http = mock(HttpClient.class);
        @SuppressWarnings("unchecked") HttpResponse<String> response = mock(HttpResponse.class);
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn("{\"status\":\"PAID\"}");
        var client = new OrderStatusClient("http://example.test", "secret-token", http);
        assertEquals("PAID", client.getStatus("ORD/123"));
        var request = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http).send(request.capture(), any(HttpResponse.BodyHandler.class));
        assertEquals("http://example.test/api/store/v1/orders/ORD%2F123", request.getValue().uri().toString());
        assertEquals("Bearer secret-token", request.getValue().headers().firstValue("Authorization").orElseThrow());
        var logger = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(OrderStatusClient.class);
        var appender = new ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            when(response.statusCode()).thenReturn(401);
            assertThrows(IllegalStateException.class, () -> client.getStatus("ORD-1"));
            assertTrue(appender.list.stream().anyMatch(event -> event.getLevel() == ch.qos.logback.classic.Level.ERROR
                    && event.getFormattedMessage().contains("ORD-1") && event.getFormattedMessage().contains("401")));
            assertTrue(appender.list.stream().noneMatch(event -> event.getFormattedMessage().contains("secret-token")));
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }
}
