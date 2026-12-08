package com.rootdock.agent.version;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.rootdock.agent.common.exceptions.ValidationException;
import java.io.ByteArrayInputStream;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

class VersionScreenshotServiceTest {
    @TempDir Path temp;
    @Test void springCreatesServiceWithAutowiredConstructor() {
        try (var context = new org.springframework.context.annotation.AnnotationConfigApplicationContext()) {
            context.registerBean(RunnerProperties.class,
                    () -> new RunnerProperties(temp.toString(), "workspace", "docker", Duration.ofSeconds(2)));
            context.register(VersionScreenshotService.class);
            context.refresh();
            assertNotNull(context.getBean(VersionScreenshotService.class));
        }
    }
    @Test void savesPngForVersionAndRejectsBadResponse() throws Exception {
        byte[] png = {(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 1};
        var client = mock(HttpClient.class);
        @SuppressWarnings("unchecked") HttpResponse<java.io.InputStream> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        when(response.headers()).thenReturn(HttpHeaders.of(Map.of("Content-Type", List.of("image/png")), (a, b) -> true));
        when(response.body()).thenReturn(new ByteArrayInputStream(png));
        doReturn(response).when(client).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
        Files.createDirectories(temp.resolve("workspace/my-site/v2"));
        var properties = new RunnerProperties(temp.toString(), "workspace", "docker", Duration.ofSeconds(2));
        var screenshot = new VersionScreenshotService(properties, "http://gotenberg:3000", "http://%s.preview.localhost", client);
        screenshot.capture("my-site", "v2");
        assertArrayEquals(png, Files.readAllBytes(temp.resolve("workspace/my-site/v2/screenshot/preview.png")));
        Path screenshotFile = temp.resolve("workspace/my-site/v2/screenshot/preview.png");
        if (screenshotFile.getFileSystem().supportedFileAttributeViews().contains("posix")) {
            assertTrue(Files.getPosixFilePermissions(screenshotFile).contains(java.nio.file.attribute.PosixFilePermission.OTHERS_READ));
            assertTrue(Files.getPosixFilePermissions(screenshotFile.getParent()).contains(java.nio.file.attribute.PosixFilePermission.OTHERS_EXECUTE));
        }
        var request = ArgumentCaptor.forClass(HttpRequest.class);
        verify(client).send(request.capture(), any(HttpResponse.BodyHandler.class));
        assertEquals("http://gotenberg:3000/forms/chromium/screenshot/url", request.getValue().uri().toString());
        assertTrue(request.getValue().headers().firstValue("Content-Type").orElseThrow().startsWith("multipart/form-data; boundary="));
        assertThrows(ValidationException.class, () -> screenshot.capture("../unsafe", "v2"));
        when(response.statusCode()).thenReturn(500);
        var logger = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(VersionScreenshotService.class);
        var appender = new ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent>();
        boolean previousAdditivity = logger.isAdditive();
        var previousLevel = logger.getLevel();
        appender.start();
        logger.addAppender(appender);
        logger.setAdditive(false);
        logger.setLevel(ch.qos.logback.classic.Level.WARN);
        try {
            assertThrows(ValidationException.class, () -> screenshot.capture("my-site", "v2"));
            assertTrue(appender.list.stream().anyMatch(event -> event.getThrowableProxy() != null
                    && event.getThrowableProxy().getMessage().contains("Gotenberg HTTP 500")));
        } finally {
            logger.detachAppender(appender);
            logger.setAdditive(previousAdditivity);
            logger.setLevel(previousLevel);
            appender.stop();
        }
    }
}
