package com.rootdock.agent.conf;

import com.rootdock.agent.common.exceptions.ValidationException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class ApiErrors {
    private static final Logger log = LoggerFactory.getLogger(ApiErrors.class);

    public static ApiError error(HttpServletRequest request, HttpStatus status, String code, String message,
                                 List<String> arguments, String version, String workspace) {
        String referenceId = (String) request.getAttribute(ReferenceIdFilter.REFERENCE_ID);
        if (referenceId == null) {
            referenceId = UUID.randomUUID().toString();
            request.setAttribute(ReferenceIdFilter.REFERENCE_ID, referenceId);
        }
        return new ApiError(Instant.now(), status.value(), status.getReasonPhrase(), code, message,
                referenceId, request.getRequestURI(), arguments, version, workspace);
    }

    @ExceptionHandler(ValidationException.class)
    ResponseEntity<ApiError> validationException(ValidationException ex, HttpServletRequest request) {
        ApiError body = error(request, ex.getStatus(), ex.getCode(), ex.getMessage(), ex.getMessageArguments(), ex.getVersion(), ex.getWorkspace());
        log.info("Validation failed [{}] {} code={} message={} referenceId={}",
                request.getMethod(), request.getRequestURI(), body.code(), body.message(), body.referenceId());
        return ResponseEntity.status(ex.getStatus()).body(body);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> validation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        var details = ex.getBindingResult().getFieldErrors().stream()
                .map(item -> item.getField() + ": " + item.getDefaultMessage()).toList();
        ApiError body = error(request, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Validation failed", details, null, null);
        log.info("Validation failed [{}] {} referenceId={} details={}", request.getMethod(), request.getRequestURI(), body.referenceId(), details);
        return ResponseEntity.badRequest().body(body);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<ApiError> constraint(ConstraintViolationException ex, HttpServletRequest request) {
        var details = ex.getConstraintViolations().stream()
                .map(item -> item.getPropertyPath() + ": " + item.getMessage()).toList();
        ApiError body = error(request, HttpStatus.BAD_REQUEST, "CONSTRAINT_VIOLATION", "Constraint violation", details, null, null);
        log.info("Constraint violation [{}] {} referenceId={} details={}", request.getMethod(), request.getRequestURI(), body.referenceId(), details);
        return ResponseEntity.badRequest().body(body);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> malformed(HttpServletRequest request) {
        return ResponseEntity.badRequest().body(error(request, HttpStatus.BAD_REQUEST, "MALFORMED_REQUEST",
                "Malformed request body", List.of(), null, null));
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ApiError> responseStatus(ResponseStatusException ex, HttpServletRequest request) {
        HttpStatus status = HttpStatus.resolve(ex.getStatusCode().value());
        if (status == null) status = HttpStatus.INTERNAL_SERVER_ERROR;
        return ResponseEntity.status(status).body(error(request, status, status.name(), ex.getReason(), List.of(), null, null));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> unexpected(Exception ex, HttpServletRequest request) {
        ApiError body = error(request, HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Internal server error", List.of(), null, null);
        log.error("Unhandled exception [{}] {} referenceId={}", request.getMethod(), request.getRequestURI(), body.referenceId(), ex);
        return ResponseEntity.internalServerError().body(body);
    }
}
