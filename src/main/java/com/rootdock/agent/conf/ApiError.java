package com.rootdock.agent.conf;

import java.time.Instant;
import java.util.List;

public record ApiError(Instant timestamp, int status, String error, String code, String message,
                       String referenceId, String path, List<String> messageArguments,
                       String version, String workspace) {}
