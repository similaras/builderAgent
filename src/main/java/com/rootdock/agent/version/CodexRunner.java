package com.rootdock.agent.version;

import com.rootdock.agent.common.exceptions.ValidationException;
import java.io.IOException;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.file.Path;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Component
public class CodexRunner {
    private static final Logger log = LoggerFactory.getLogger(CodexRunner.class);
    private final RunnerProperties properties;
    private final String instructionsFile;
    private final String composeDirectory;

    public CodexRunner(RunnerProperties properties) { this(properties, "", ""); }

    public CodexRunner(RunnerProperties properties, String instructionsFile) { this(properties, instructionsFile, ""); }

    @Autowired
    public CodexRunner(RunnerProperties properties, @Value("${runner.instructions-file:}") String instructionsFile,
                       @Value("${runner.compose-directory:}") String composeDirectory) {
        this.properties = properties;
        this.instructionsFile = instructionsFile;
        this.composeDirectory = composeDirectory;
    }

    public String run(Path workspace, String prompt) {
        return run(workspace, prompt, null);
    }

    public String run(Path workspace, String prompt, String containerName) {
        Process process = null;
        Path outputFile = null;
        try {
            String instructions = loadInstructions();
            String combinedPrompt = "Agent instructions (apply to every task):\n" + instructions.strip()
                    + "\n\nUser task:\n" + prompt;
            outputFile = Files.createTempFile("builder-agent-result-", ".txt");
            var command = new java.util.ArrayList<>(java.util.List.of(properties.dockerExecutable(), "compose", "run", "--rm", "-T"));
            if (containerName != null) command.addAll(java.util.List.of("--name", containerName));
            command.addAll(java.util.List.of("codex", combinedPrompt));
            ProcessBuilder builder = new ProcessBuilder(command);
            builder.directory((composeDirectory.isBlank() ? properties.projectPath() : Path.of(composeDirectory)).toFile());
            builder.environment().put("WORKSPACE_PATH", workspace.toString());
            // Codex writes its final response to stdout; progress remains in stderr.
            builder.redirectOutput(outputFile.toFile());
            process = builder.start();
            Process runningProcess = process;
            Thread progressLogger = Thread.ofVirtual().start(() -> {
                try (var reader = new BufferedReader(new InputStreamReader(runningProcess.getErrorStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        log.info("Codex [{}]: {}", containerName != null ? containerName : workspace, line);
                    }
                } catch (IOException exception) {
                    log.warn("Could not read Codex progress output", exception);
                }
            });
            process.getOutputStream().close();
            if (!process.waitFor(properties.timeout().toMillis(), TimeUnit.MILLISECONDS)) {
                throw new ValidationException(HttpStatus.GATEWAY_TIMEOUT, "Codex execution timed out", null, null);
            }
            progressLogger.join(2000);
            if (process.exitValue() != 0) {
                throw new ValidationException(HttpStatus.BAD_GATEWAY,
                        "Codex execution failed with exit code " + process.exitValue(), null, null);
            }
            if (Files.size(outputFile) > 1024 * 1024) {
                throw new ValidationException(HttpStatus.BAD_GATEWAY, "Agent response exceeds 1 MiB", null, null);
            }
            return Files.readString(outputFile, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new ValidationException(HttpStatus.BAD_GATEWAY, "Could not run Docker Compose", null, null);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ValidationException(HttpStatus.SERVICE_UNAVAILABLE, "Execution interrupted", null, null);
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
            try {
                if (process != null && containerName != null && !removeContainer(containerName))
                    throw new IllegalStateException("Could not verify agent container removal");
            } finally {
                if (outputFile != null) {
                    try { Files.deleteIfExists(outputFile); }
                    catch (IOException exception) {
                        System.getLogger(getClass().getName()).log(System.Logger.Level.WARNING, "Could not delete agent output file", exception);
                    }
                }
            }
        }
    }

    private String loadInstructions() {
        Path instructionsPath = instructionsFile.isBlank()
                ? properties.projectPath().resolve("agent-instructions.md")
                : Path.of(instructionsFile);
        try {
            if (Files.size(instructionsPath) > 32 * 1024) {
                throw new ValidationException(HttpStatus.INTERNAL_SERVER_ERROR, "Agent instructions exceed 32 KiB", null, null);
            }
            String instructions = Files.readString(instructionsPath, StandardCharsets.UTF_8);
            if (instructions.isBlank()) {
                throw new ValidationException(HttpStatus.INTERNAL_SERVER_ERROR, "Agent instructions are empty", null, null);
            }
            return instructions;
        } catch (IOException exception) {
            throw new ValidationException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not read agent-instructions.md", null, null);
        }
    }

    public boolean removeContainer(String name) {
        boolean interrupted = Thread.interrupted();
        try {
            Process list = new ProcessBuilder(properties.dockerExecutable(), "ps", "-aq", "--filter", "name=^/" + name + "$")
                    .redirectError(ProcessBuilder.Redirect.INHERIT).start();
            if (!list.waitFor(15, TimeUnit.SECONDS) || list.exitValue() != 0) return false;
            byte[] output = list.getInputStream().readAllBytes();
            if (new String(output, java.nio.charset.StandardCharsets.UTF_8).isBlank()) return true;
            Process remove = new ProcessBuilder(properties.dockerExecutable(), "rm", "-f", name)
                    .redirectError(ProcessBuilder.Redirect.INHERIT).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            return remove.waitFor(30, TimeUnit.SECONDS) && remove.exitValue() == 0;
        } catch (IOException | InterruptedException exception) {
            if (exception instanceof InterruptedException) Thread.currentThread().interrupt();
            return false;
        } finally {
            if (interrupted) Thread.currentThread().interrupt();
        }
    }
}
