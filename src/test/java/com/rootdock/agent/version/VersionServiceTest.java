package com.rootdock.agent.version;

import com.rootdock.agent.common.exceptions.ValidationException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import static org.junit.jupiter.api.Assertions.*;

class VersionServiceTest {
    @TempDir Path temporary;

    private VersionService service(String script) throws Exception {
        Files.writeString(temporary.resolve("agent-instructions.md"), "Initial rules");
        Path executable = temporary.resolve("fake-docker");
        Files.writeString(executable, "#!/bin/sh\n" + script + "\n");
        assertTrue(executable.toFile().setExecutable(true));
        var properties = new RunnerProperties(temporary.toString(), "workspace", executable.toString(), Duration.ofSeconds(2));
        return new VersionService(properties, new CodexRunner(properties));
    }

    @Test void readsInstructionsFromConfiguredPath() throws Exception {
        Path instructions = temporary.resolve("separate-instructions.md");
        Files.writeString(instructions, "Separate instructions");
        Path executable = temporary.resolve("fake-docker");
        Files.writeString(executable, "#!/bin/sh\nprintf '%s' \"$6\"\n");
        assertTrue(executable.toFile().setExecutable(true));
        var properties = new RunnerProperties(temporary.toString(), "workspace", executable.toString(), Duration.ofSeconds(2));
        Path workspace = Files.createDirectory(temporary.resolve("work"));
        var output = new CodexRunner(properties, instructions.toString()).run(workspace, "hello");
        assertTrue(output.contains("Separate instructions"));
    }

    @Test void runsComposeFromConfiguredDirectory() throws Exception {
        Path instructions = temporary.resolve("instructions.md");
        Files.writeString(instructions, "Rules");
        Path executable = temporary.resolve("fake-docker");
        Files.writeString(executable, "#!/bin/sh\npwd\n");
        assertTrue(executable.toFile().setExecutable(true));
        Path composeDirectory = Files.createDirectory(temporary.resolve("compose"));
        Path workspace = Files.createDirectory(temporary.resolve("work"));
        var properties = new RunnerProperties(temporary.resolve("unreachable-project").toString(), "workspace", executable.toString(), Duration.ofSeconds(2));
        var runner = new CodexRunner(properties, instructions.toString(), composeDirectory.toString());
        assertEquals(composeDirectory.toRealPath(), Path.of(runner.run(workspace, "hello").strip()).toRealPath());
    }

    @Test void savesCodexProgressSeparatelyFromResult() throws Exception {
        var logger = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(CodexRunner.class);
        var previousLevel = logger.getLevel();
        logger.setLevel(ch.qos.logback.classic.Level.INFO);
        var appender = new ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            var service = service("printf 'progress message' >&2\nprintf 'final answer'");
            var result = service.create("site", "hello");
            assertEquals("final answer", result.output());
            assertTrue(appender.list.stream().anyMatch(event -> event.getFormattedMessage().contains("progress message")));
            assertTrue(appender.list.stream().noneMatch(event -> event.getFormattedMessage().contains("final answer")));
        } finally {
            logger.detachAppender(appender);
            logger.setLevel(previousLevel);
            appender.stop();
        }
    }

    @Test void initializationRollbackRemovesCreatedWorkspace() throws Exception {
        var service = service("#!/bin/sh\nexit 0\n");
        Path project = temporary.resolve("workspace/my-site");
        Files.createDirectories(project.resolve("v1/screenshot"));
        Files.writeString(project.resolve("v1/screenshot/preview.png"), "image");
        org.springframework.transaction.support.TransactionSynchronizationManager.initSynchronization();
        try {
            service.cleanupInitializedProjectOnRollback("my-site");
            org.springframework.transaction.support.TransactionSynchronizationManager.getSynchronizations().forEach(
                    callback -> callback.afterCompletion(org.springframework.transaction.support.TransactionSynchronization.STATUS_ROLLED_BACK));
            assertFalse(Files.exists(project));
        } finally { org.springframework.transaction.support.TransactionSynchronizationManager.clearSynchronization(); }
    }

    @Test void copiesFromVersionWithoutStartingRunnerWhenPromptEmpty() throws Exception {
        var properties = new RunnerProperties(temporary.toString(), "workspace", "unused", java.time.Duration.ofSeconds(2));
        var runner = org.mockito.Mockito.mock(CodexRunner.class);
        var service = new VersionService(properties, runner);
        Path source = temporary.resolve("workspace/site/v1");
        Files.createDirectories(source);
        Files.writeString(source.resolve("content.txt"), "original");
        var result = service.create("site", "", "container", "v1");
        assertEquals("v2", result.version());
        assertFalse(result.containerExecuted());
        assertEquals("Restored from v1", result.output());
        assertEquals("original", Files.readString(Path.of(result.workspace()).resolve("content.txt")));
        assertEquals(Path.of("v2"), Files.readSymbolicLink(source.getParent().resolve("latest")));
        org.mockito.Mockito.verifyNoInteractions(runner);
    }

    @Test void archivesWorkspaceWithoutFollowingSymlinksAndRestoresOnRollback() throws Exception {
        var service = service("#!/bin/sh\nexit 0\n");
        Path project = temporary.resolve("workspace/my-site");
        Path external = temporary.resolve("outside");
        Files.createDirectories(project.resolve("v1/nested"));
        Files.createDirectories(external);
        Files.writeString(external.resolve("keep"), "safe");
        Files.createSymbolicLink(project.resolve("link"), external);
        org.springframework.transaction.support.TransactionSynchronizationManager.initSynchronization();
        try {
            service.stageWorkspaceDeletion("my-site");
            assertFalse(Files.exists(project));
            var callbacks = org.springframework.transaction.support.TransactionSynchronizationManager.getSynchronizations();
            callbacks.forEach(callback -> callback.afterCompletion(org.springframework.transaction.support.TransactionSynchronization.STATUS_ROLLED_BACK));
            assertTrue(Files.exists(project));
        } finally { org.springframework.transaction.support.TransactionSynchronizationManager.clearSynchronization(); }
        org.springframework.transaction.support.TransactionSynchronizationManager.initSynchronization();
        try {
            service.stageWorkspaceDeletion("my-site");
            var callbacks = org.springframework.transaction.support.TransactionSynchronizationManager.getSynchronizations();
            callbacks.forEach(org.springframework.transaction.support.TransactionSynchronization::afterCommit);
            callbacks.forEach(callback -> callback.afterCompletion(org.springframework.transaction.support.TransactionSynchronization.STATUS_COMMITTED));
            assertFalse(Files.exists(project));
            try (var archived = Files.list(temporary.resolve("workspace/deleted"))) {
                var directories = archived.toList();
                assertEquals(1, directories.size());
                assertTrue(directories.get(0).getFileName().toString().startsWith("my-site-"));
                assertTrue(Files.isDirectory(directories.get(0).resolve("v1/nested")));
                assertTrue(Files.isSymbolicLink(directories.get(0).resolve("link")));
            }
            assertTrue(Files.exists(external.resolve("keep")));
        } finally { org.springframework.transaction.support.TransactionSynchronizationManager.clearSynchronization(); }
    }

    @Test void historyListsVersionDirectoriesInNumericOrder() throws Exception {
        var service = service("#!/bin/sh\nexit 0\n");
        Path project = temporary.resolve("workspace/my-site");
        Files.createDirectories(project.resolve("v1"));
        Files.createDirectories(project.resolve("v2"));
        Files.createDirectories(project.resolve("v10"));
        Files.createDirectories(project.resolve("other"));
        Files.createSymbolicLink(project.resolve("v11"), project.resolve("v1"));
        Files.writeString(project.resolve("v12"), "not a directory");
        assertEquals(java.util.List.of("v10", "v2", "v1"), service.history("my-site"));
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ValidationException.class, () -> service.history("missing")).getStatus());
    }

    @Test void createsCopiesAndPassesPromptAsOneArgument() throws Exception {
        var service = service("[ \"$1 $2 $3 $4 $5\" = 'compose run --rm -T codex' ] || exit 9\n[ \"$#\" = 6 ] || exit 10\nprintf '%s' \"$6\" > \"$WORKSPACE_PATH/prompt.txt\"\ncat > \"$WORKSPACE_PATH/stdin.txt\"");
        String prompt = "hello 'quoted' $(touch forbidden)\nsecond line";
        var first = service.create("userb", prompt);
        assertEquals("v1", first.version());
        assertEquals("Agent instructions (apply to every task):\nInitial rules\n\nUser task:\n" + prompt,
                Files.readString(Path.of(first.workspace()).resolve("prompt.txt")));
        assertEquals("", Files.readString(Path.of(first.workspace()).resolve("stdin.txt")));
        Files.createDirectories(Path.of(first.workspace()).resolve("nested"));
        Files.writeString(Path.of(first.workspace()).resolve("nested/file.txt"), "original");
        Files.writeString(temporary.resolve("agent-instructions.md"), "Updated rules");
        var second = service.create("userb", "next");
        assertEquals("v2", second.version());
        assertEquals("original", Files.readString(Path.of(second.workspace()).resolve("nested/file.txt")));
        assertEquals("Agent instructions (apply to every task):\nUpdated rules\n\nUser task:\nnext",
                Files.readString(Path.of(second.workspace()).resolve("prompt.txt")));
        assertFalse(Files.exists(temporary.resolve("forbidden")));
    }

    @Test void initializesProjectAndDoesNotOverwriteExistingVersion() throws Exception {
        var service = service("exit 0");
        Path project = temporary.resolve("workspace/projects/project1");
        Files.createDirectories(project.resolve("nested"));
        Files.writeString(project.resolve("nested/index.php"), "template");
        var result = service.initiate("userb", "project1");
        assertEquals("v1", result.version());
        Path version = temporary.resolve("workspace/userb/v1");
        if (version.getFileSystem().supportedFileAttributeViews().contains("posix")) {
            var permissions = Files.getPosixFilePermissions(version);
            assertTrue(permissions.contains(java.nio.file.attribute.PosixFilePermission.OTHERS_READ));
            assertTrue(permissions.contains(java.nio.file.attribute.PosixFilePermission.OTHERS_EXECUTE));
        }
        assertEquals(Path.of("v1"), Files.readSymbolicLink(temporary.resolve("workspace/userb/latest")));
        assertEquals("template", Files.readString(temporary.resolve("workspace/userb/v1/nested/index.php")));
        assertEquals(HttpStatus.CONFLICT, assertThrows(ValidationException.class,
                () -> service.initiate("userb", "project1")).getStatus());
        assertEquals("template", Files.readString(project.resolve("nested/index.php")));
    }

    @Test void rejectsUnsafeOrMissingProject() throws Exception {
        var service = service("exit 0");
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ValidationException.class,
                () -> service.initiate("usera", "../escape")).getStatus());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ValidationException.class,
                () -> service.initiate("projects", "project1")).getStatus());
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ValidationException.class,
                () -> service.initiate("usera", "missing")).getStatus());
        Path project = temporary.resolve("workspace/projects/project1");
        Files.createDirectories(project);
        Files.createSymbolicLink(project.resolve("external"), temporary);
        assertThrows(ValidationException.class, () -> service.initiate("usera", "project1"));
        assertFalse(Files.exists(temporary.resolve("workspace/usera/v1")));
    }

    @Test void keepsFailedVersionAndReturnsFailure() throws Exception {
        var service = service("exit 7");
        var error = assertThrows(ValidationException.class, () -> service.create("usera", "test"));
        assertEquals(HttpStatus.BAD_GATEWAY, error.getStatus());
        assertEquals("v1", error.getVersion());
        assertTrue(Files.isDirectory(Path.of(error.getWorkspace())));
        assertEquals("v2", assertThrows(ValidationException.class, () -> service.create("usera", "retry")).getVersion());
    }

    @Test void latestPointsToLastSuccessfulVersion() throws Exception {
        var service = service("exit 0");
        assertEquals("v1", service.create("usera", "first").version());
        assertEquals("v2", service.create("usera", "second").version());
        Path latest = temporary.resolve("workspace/usera/latest");
        assertEquals(Path.of("v2"), Files.readSymbolicLink(latest));
        Files.writeString(temporary.resolve("fake-docker"), "#!/bin/sh\nexit 7\n");
        assertThrows(ValidationException.class, () -> service.create("usera", "fails"));
        assertEquals(Path.of("v2"), Files.readSymbolicLink(latest));
    }

    @Test void rejectsTraversalAndSymlinkUserDirectory() throws Exception {
        var service = service("exit 0");
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ValidationException.class,
                () -> service.create("../escape", "test")).getStatus());
        Files.createDirectories(temporary.resolve("workspace"));
        Files.createSymbolicLink(temporary.resolve("workspace/usera"), temporary);
        assertThrows(ValidationException.class, () -> service.create("usera", "test"));
        assertFalse(Files.exists(temporary.resolve("v1")));
    }

    @Test void continuesAfter999() throws Exception {
        var service = service("exit 0");
        Files.createDirectories(temporary.resolve("workspace/usera/v999"));
        assertEquals("v1000", service.create("usera", "test").version());
        assertEquals("v1001", service.create("usera", "test").version());
    }

    @Test void recognizesOldThreeDigitVersions() throws Exception {
        var service = service("exit 0");
        Files.createDirectories(temporary.resolve("workspace/usera/v001"));
        Files.writeString(temporary.resolve("workspace/usera/v001/content.txt"), "existing");
        var result = service.create("usera", "test");
        assertEquals("v2", result.version());
        assertEquals("existing", Files.readString(Path.of(result.workspace()).resolve("content.txt")));
    }

    @Test void continuesAfter9999() throws Exception {
        var service = service("exit 0");
        Files.createDirectories(temporary.resolve("workspace/usera/v9999"));
        assertEquals("v10000", service.create("usera", "test").version());
    }

    @Test void ordersUnpaddedVersionsNumerically() throws Exception {
        var service = service("exit 0");
        Files.createDirectories(temporary.resolve("workspace/usera/v9"));
        Files.createDirectories(temporary.resolve("workspace/usera/v10"));
        Files.writeString(temporary.resolve("workspace/usera/v10/content.txt"), "latest");
        var result = service.create("usera", "test");
        assertEquals("v11", result.version());
        assertEquals("latest", Files.readString(Path.of(result.workspace()).resolve("content.txt")));
    }

    @Test void createsNewVersionFromSelectedOlderVersion() throws Exception {
        var service = service("exit 0");
        Path user = temporary.resolve("workspace/usera");
        Files.createDirectories(user.resolve("v1"));
        Files.createDirectories(user.resolve("v2"));
        Files.writeString(user.resolve("v1/content.txt"), "older");
        Files.writeString(user.resolve("v2/content.txt"), "latest");
        var result = service.create("usera", "test", null, "v1");
        assertEquals("v3", result.version());
        assertEquals("older", Files.readString(Path.of(result.workspace()).resolve("content.txt")));
        assertEquals("latest", Files.readString(user.resolve("v2/content.txt")));
    }

    @Test void recordsAutomaticallySelectedSourceBeforeRunningAgent() throws Exception {
        var service = service("exit 7");
        Path user = temporary.resolve("workspace/usera");
        Files.createDirectories(user.resolve("v1"));
        Files.createDirectories(user.resolve("v2"));
        var recorded = new java.util.ArrayList<String>();
        assertThrows(ValidationException.class,
                () -> service.create("usera", "test", null, null, recorded::add));
        assertEquals(java.util.List.of("v2"), recorded);
    }

    @Test void rejectsMissingOrUnsafeSourceVersion() throws Exception {
        var service = service("exit 0");
        Path user = temporary.resolve("workspace/usera");
        Files.createDirectories(user.resolve("v1"));
        Files.createSymbolicLink(user.resolve("v2"), temporary);
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ValidationException.class,
                () -> service.create("usera", "test", null, "v9")).getStatus());
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ValidationException.class,
                () -> service.create("usera", "test", null, "v2")).getStatus());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ValidationException.class,
                () -> service.create("usera", "test", null, "../v1")).getStatus());
        assertFalse(Files.exists(user.resolve("v3")));
    }

    @Test void namesAndChecksCleanupForJobContainers() throws Exception {
        var service = service("if [ \"$1\" = ps ]; then exit 0; fi\n" +
                "[ \"$1 $2 $3 $4 $5 $6 $7\" = 'compose run --rm -T --name builder-job-test codex' ] || exit 9\n" +
                "printf '%s' \"$8\" > \"$WORKSPACE_PATH/prompt.txt\"\nprintf 'Agent response'");
        var result = service.create("usera", "hello", "builder-job-test");
        assertEquals("Agent instructions (apply to every task):\nInitial rules\n\nUser task:\nhello",
                Files.readString(Path.of(result.workspace()).resolve("prompt.txt")));
        assertEquals("Agent response", result.output());
    }

    @Test void rejectsMissingInstructions() throws Exception {
        var service = service("exit 0");
        Files.delete(temporary.resolve("agent-instructions.md"));
        var error = assertThrows(ValidationException.class, () -> service.create("usera", "test"));
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, error.getStatus());
        assertEquals("Could not read agent-instructions.md", error.getMessage());
    }

    @Test void rejectsConcurrentVersionForSameUser() throws Exception {
        var properties = new RunnerProperties(temporary.toString(), "workspace", "unused", Duration.ofSeconds(2));
        var entered = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        var runner = new CodexRunner(properties) {
            @Override public String run(Path workspace, String prompt) {
                entered.countDown();
                try {
                    assertTrue(release.await(5, java.util.concurrent.TimeUnit.SECONDS));
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException(exception);
                }
                return "done";
            }
        };
        var service = new VersionService(properties, runner);
        try (var executor = java.util.concurrent.Executors.newSingleThreadExecutor()) {
            var first = executor.submit(() -> service.create("usera", "first"));
            try {
                assertTrue(entered.await(5, java.util.concurrent.TimeUnit.SECONDS));
                assertEquals(HttpStatus.CONFLICT, assertThrows(ValidationException.class,
                        () -> service.create("usera", "second")).getStatus());
            } finally {
                release.countDown();
            }
            assertEquals("v1", first.get().version());
        }
    }

    @Test void timesOut() throws Exception {
        var service = service("sleep 10");
        assertEquals(HttpStatus.GATEWAY_TIMEOUT, assertThrows(ValidationException.class,
                () -> service.create("usera", "test")).getStatus());
    }
}
