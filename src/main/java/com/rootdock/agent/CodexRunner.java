package com.rootdock.agent;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class CodexRunner {
    private final RunnerProperties properties;

    public CodexRunner(RunnerProperties properties) { this.properties = properties; }

    public void run(Path workspace, String prompt) {
        Process process = null;
        try {
            ProcessBuilder builder = new ProcessBuilder(properties.dockerExecutable(), "compose", "run", "--rm", "-T", "codex", prompt);
            builder.directory(properties.projectPath().toFile());
            builder.environment().put("WORKSPACE_PATH", workspace.toString());
            // Stream output to application logs, without buffering it in memory.
            builder.redirectOutput(ProcessBuilder.Redirect.INHERIT);
            builder.redirectError(ProcessBuilder.Redirect.INHERIT);
            process = builder.start();
            process.getOutputStream().close();
            if (!process.waitFor(properties.timeout().toMillis(), TimeUnit.MILLISECONDS)) {
                throw new VersionService.RunFailure(HttpStatus.GATEWAY_TIMEOUT, "Codex execution timed out", null, null);
            }
            if (process.exitValue() != 0) {
                throw new VersionService.RunFailure(HttpStatus.BAD_GATEWAY,
                        "Codex execution failed with exit code " + process.exitValue(), null, null);
            }
        } catch (IOException exception) {
            throw new VersionService.RunFailure(HttpStatus.BAD_GATEWAY, "Could not run Docker Compose", null, null);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new VersionService.RunFailure(HttpStatus.SERVICE_UNAVAILABLE, "Execution interrupted", null, null);
        } finally {
            if (process != null && process.isAlive()) {
                try {
                    process.descendants().forEach(ProcessHandle::destroyForcibly);
                } catch (RuntimeException exception) {
                    // Some restricted hosts do not permit process enumeration.
                    System.getLogger(CodexRunner.class.getName()).log(System.Logger.Level.WARNING,
                            "Could not stop descendant processes", exception);
                } finally {
                    process.destroyForcibly();
                }
            }
        }
    }
}
