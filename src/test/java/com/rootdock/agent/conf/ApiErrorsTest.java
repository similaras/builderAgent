package com.rootdock.agent.conf;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.rootdock.agent.common.exceptions.ValidationException;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.*;

class ApiErrorsTest {
    @Test void logsValidationMessageAndReferenceId() {
        var logger = (Logger) LoggerFactory.getLogger(ApiErrors.class);
        var oldLevel = logger.getLevel();
        logger.setLevel(Level.INFO);
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            var request = new MockHttpServletRequest("POST", "/api/v1/versions/initiate");
            request.setAttribute(ReferenceIdFilter.REFERENCE_ID, "ref-123");
            var response = new ApiErrors().validationException(
                    new ValidationException(HttpStatus.BAD_GATEWAY, "Could not generate preview screenshot", null, null), request);
            assertEquals(HttpStatus.BAD_GATEWAY, response.getStatusCode());
            assertTrue(appender.list.stream().anyMatch(event -> event.getFormattedMessage().contains("message=Could not generate preview screenshot")
                    && event.getFormattedMessage().contains("referenceId=ref-123")));
        } finally {
            logger.detachAppender(appender);
            logger.setLevel(oldLevel);
            appender.stop();
        }
    }
}
