package com.rootdock.agent;

import org.springframework.http.ProblemDetail;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiErrors {
    @ExceptionHandler(VersionService.RunFailure.class)
    ProblemDetail execution(VersionService.RunFailure exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(exception.status, exception.getMessage());
        if (exception.version != null) problem.setProperty("version", exception.version);
        if (exception.workspace != null) problem.setProperty("workspace", exception.workspace);
        return problem;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail validation(MethodArgumentNotValidException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "Invalid request fields: " + exception.getBindingResult().getFieldErrors().stream()
                        .map(error -> error.getField()).distinct().sorted().collect(java.util.stream.Collectors.joining(", ")));
    }
}
