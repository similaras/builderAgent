package com.rootdock.agent.common.exceptions;

import com.rootdock.agent.common.exceptions.descriptor.ApiErrorDescriptor;
import java.util.Arrays;
import java.util.IllegalFormatException;
import java.util.List;
import org.springframework.http.HttpStatus;

public class ValidationException extends RuntimeException {
    public static final HttpStatus UNPROCESSABLE_CONTENT = HttpStatus.UNPROCESSABLE_CONTENT;
    private final HttpStatus status;
    private final String version;
    private final String workspace;
    private final String code;
    private final List<String> messageArguments;

    public ValidationException(String code, String message) { this(code, message, List.of()); }
    private ValidationException(String code, String message, List<String> messageArguments) {
        super(message);
        this.status = UNPROCESSABLE_CONTENT;
        this.version = null;
        this.workspace = null;
        this.code = code;
        this.messageArguments = messageArguments;
    }
    public ValidationException(HttpStatus status, String message, String version, String workspace) {
        super(message);
        this.status = status;
        this.code = status.name();
        this.messageArguments = List.of();
        this.version = version;
        this.workspace = workspace;
    }
    public HttpStatus getStatus() { return status; }
    public String getVersion() { return version; }
    public String getWorkspace() { return workspace; }
    public ValidationException(ApiErrorDescriptor descriptor) {
        this(descriptor.code(), descriptor.defaultMessage(), List.of());
    }
    public ValidationException(ApiErrorDescriptor descriptor, Object... args) {
        this(descriptor.code(), format(descriptor.defaultMessage(), args), toMessageArguments(args));
    }
    public String getCode() { return code; }
    public List<String> getMessageArguments() { return messageArguments; }

    private static String format(String template, Object... args) {
        if (template == null || args == null || args.length == 0) return template;
        try { return String.format(template, args); }
        catch (IllegalFormatException ignored) { return template; }
    }
    private static List<String> toMessageArguments(Object... args) {
        if (args == null || args.length == 0) return List.of();
        return Arrays.stream(args).map(String::valueOf).toList();
    }
}
