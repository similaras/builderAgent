package com.rootdock.agent.common.exceptions.descriptor;

import org.springframework.http.HttpStatus;

public interface ApiErrorDescriptor {
    String code();
    HttpStatus httpStatus();
    String defaultMessage();
    String category();
}
