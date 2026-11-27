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
                "userId: 1–64 letters, digits, underscores or hyphens (first character alphanumeric); prompt: 1–32000 characters, nonblank, no NUL; fromVersion: optional, v followed by digits, max 32 characters");
    }
}
