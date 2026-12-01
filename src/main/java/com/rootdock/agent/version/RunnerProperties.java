package com.rootdock.agent.version;

import java.nio.file.Path;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("runner")
public record RunnerProperties(
        @DefaultValue(".") String projectDirectory,
        @DefaultValue("workspace") String workspaceDirectory,
        @DefaultValue("docker") String dockerExecutable,
        @DefaultValue("30m") Duration timeout) {
    public RunnerProperties {
        if (timeout == null || timeout.isNegative() || timeout.isZero()) {
            throw new IllegalArgumentException("runner.timeout must be positive");
        }
    }

    Path projectPath() { return Path.of(projectDirectory).toAbsolutePath().normalize(); }
    Path workspacePath() { return projectPath().resolve(workspaceDirectory).normalize(); }
}
