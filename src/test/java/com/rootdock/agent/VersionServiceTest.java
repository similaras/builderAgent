package com.rootdock.agent;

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

    @Test void createsCopiesAndPassesPromptAsOneArgument() throws Exception {
        var service = service("[ \"$1 $2 $3 $4 $5\" = 'compose run --rm -T codex' ] || exit 9\n[ \"$#\" = 6 ] || exit 10\nprintf '%s' \"$6\" > \"$WORKSPACE_PATH/prompt.txt\"\ncat > \"$WORKSPACE_PATH/stdin.txt\"");
        String prompt = "hello 'quoted' $(touch forbidden)\nsecond line";
        var first = service.create("user2", prompt);
        assertEquals("v1", first.version());
        assertEquals("Agent instructions (apply to every task):\nInitial rules\n\nUser task:\n" + prompt,
                Files.readString(Path.of(first.workspace()).resolve("prompt.txt")));
        assertEquals("", Files.readString(Path.of(first.workspace()).resolve("stdin.txt")));
        Files.createDirectories(Path.of(first.workspace()).resolve("nested"));
        Files.writeString(Path.of(first.workspace()).resolve("nested/file.txt"), "original");
        Files.writeString(temporary.resolve("agent-instructions.md"), "Updated rules");
        var second = service.create("user2", "next");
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
        var result = service.initiate("user2", "project1");
        assertEquals("v1", result.version());
        assertEquals(Path.of("v1"), Files.readSymbolicLink(temporary.resolve("workspace/user2/latest")));
        assertEquals("template", Files.readString(temporary.resolve("workspace/user2/v1/nested/index.php")));
        assertEquals(HttpStatus.CONFLICT, assertThrows(VersionService.RunFailure.class,
                () -> service.initiate("user2", "project1")).status);
        assertEquals("template", Files.readString(project.resolve("nested/index.php")));
    }

    @Test void rejectsUnsafeOrMissingProject() throws Exception {
        var service = service("exit 0");
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(VersionService.RunFailure.class,
                () -> service.initiate("user1", "../escape")).status);
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(VersionService.RunFailure.class,
                () -> service.initiate("projects", "project1")).status);
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(VersionService.RunFailure.class,
                () -> service.initiate("user1", "missing")).status);
        Path project = temporary.resolve("workspace/projects/project1");
        Files.createDirectories(project);
        Files.createSymbolicLink(project.resolve("external"), temporary);
        assertThrows(VersionService.RunFailure.class, () -> service.initiate("user1", "project1"));
        assertFalse(Files.exists(temporary.resolve("workspace/user1/v1")));
    }

    @Test void keepsFailedVersionAndReturnsFailure() throws Exception {
        var service = service("exit 7");
        var error = assertThrows(VersionService.RunFailure.class, () -> service.create("user1", "test"));
        assertEquals(HttpStatus.BAD_GATEWAY, error.status);
        assertEquals("v1", error.version);
        assertTrue(Files.isDirectory(Path.of(error.workspace)));
        assertEquals("v2", assertThrows(VersionService.RunFailure.class, () -> service.create("user1", "retry")).version);
    }

    @Test void latestPointsToLastSuccessfulVersion() throws Exception {
        var service = service("exit 0");
        assertEquals("v1", service.create("user1", "first").version());
        assertEquals("v2", service.create("user1", "second").version());
        Path latest = temporary.resolve("workspace/user1/latest");
        assertEquals(Path.of("v2"), Files.readSymbolicLink(latest));
        Files.writeString(temporary.resolve("fake-docker"), "#!/bin/sh\nexit 7\n");
        assertThrows(VersionService.RunFailure.class, () -> service.create("user1", "fails"));
        assertEquals(Path.of("v2"), Files.readSymbolicLink(latest));
    }

    @Test void rejectsTraversalAndSymlinkUserDirectory() throws Exception {
        var service = service("exit 0");
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(VersionService.RunFailure.class,
                () -> service.create("../escape", "test")).status);
        Files.createDirectories(temporary.resolve("workspace"));
        Files.createSymbolicLink(temporary.resolve("workspace/user1"), temporary);
        assertThrows(VersionService.RunFailure.class, () -> service.create("user1", "test"));
        assertFalse(Files.exists(temporary.resolve("v1")));
    }

    @Test void continuesAfter999() throws Exception {
        var service = service("exit 0");
        Files.createDirectories(temporary.resolve("workspace/user1/v999"));
        assertEquals("v1000", service.create("user1", "test").version());
        assertEquals("v1001", service.create("user1", "test").version());
    }

    @Test void recognizesOldThreeDigitVersions() throws Exception {
        var service = service("exit 0");
        Files.createDirectories(temporary.resolve("workspace/user1/v001"));
        Files.writeString(temporary.resolve("workspace/user1/v001/content.txt"), "existing");
        var result = service.create("user1", "test");
        assertEquals("v2", result.version());
        assertEquals("existing", Files.readString(Path.of(result.workspace()).resolve("content.txt")));
    }

    @Test void continuesAfter9999() throws Exception {
        var service = service("exit 0");
        Files.createDirectories(temporary.resolve("workspace/user1/v9999"));
        assertEquals("v10000", service.create("user1", "test").version());
    }

    @Test void ordersUnpaddedVersionsNumerically() throws Exception {
        var service = service("exit 0");
        Files.createDirectories(temporary.resolve("workspace/user1/v9"));
        Files.createDirectories(temporary.resolve("workspace/user1/v10"));
        Files.writeString(temporary.resolve("workspace/user1/v10/content.txt"), "latest");
        var result = service.create("user1", "test");
        assertEquals("v11", result.version());
        assertEquals("latest", Files.readString(Path.of(result.workspace()).resolve("content.txt")));
    }

    @Test void createsNewVersionFromSelectedOlderVersion() throws Exception {
        var service = service("exit 0");
        Path user = temporary.resolve("workspace/user1");
        Files.createDirectories(user.resolve("v1"));
        Files.createDirectories(user.resolve("v2"));
        Files.writeString(user.resolve("v1/content.txt"), "older");
        Files.writeString(user.resolve("v2/content.txt"), "latest");
        var result = service.create("user1", "test", null, "v1");
        assertEquals("v3", result.version());
        assertEquals("older", Files.readString(Path.of(result.workspace()).resolve("content.txt")));
        assertEquals("latest", Files.readString(user.resolve("v2/content.txt")));
    }

    @Test void recordsAutomaticallySelectedSourceBeforeRunningAgent() throws Exception {
        var service = service("exit 7");
        Path user = temporary.resolve("workspace/user1");
        Files.createDirectories(user.resolve("v1"));
        Files.createDirectories(user.resolve("v2"));
        var recorded = new java.util.ArrayList<String>();
        assertThrows(VersionService.RunFailure.class,
                () -> service.create("user1", "test", null, null, recorded::add));
        assertEquals(java.util.List.of("v2"), recorded);
    }

    @Test void rejectsMissingOrUnsafeSourceVersion() throws Exception {
        var service = service("exit 0");
        Path user = temporary.resolve("workspace/user1");
        Files.createDirectories(user.resolve("v1"));
        Files.createSymbolicLink(user.resolve("v2"), temporary);
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(VersionService.RunFailure.class,
                () -> service.create("user1", "test", null, "v9")).status);
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(VersionService.RunFailure.class,
                () -> service.create("user1", "test", null, "v2")).status);
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(VersionService.RunFailure.class,
                () -> service.create("user1", "test", null, "../v1")).status);
        assertFalse(Files.exists(user.resolve("v3")));
    }

    @Test void namesAndChecksCleanupForJobContainers() throws Exception {
        var service = service("if [ \"$1\" = ps ]; then exit 0; fi\n" +
                "[ \"$1 $2 $3 $4 $5 $6 $7\" = 'compose run --rm -T --name builder-job-test codex' ] || exit 9\n" +
                "printf '%s' \"$8\" > \"$WORKSPACE_PATH/prompt.txt\"\nprintf 'Agent response'");
        var result = service.create("user1", "hello", "builder-job-test");
        assertEquals("Agent instructions (apply to every task):\nInitial rules\n\nUser task:\nhello",
                Files.readString(Path.of(result.workspace()).resolve("prompt.txt")));
        assertEquals("Agent response", result.output());
    }

    @Test void rejectsMissingInstructions() throws Exception {
        var service = service("exit 0");
        Files.delete(temporary.resolve("agent-instructions.md"));
        var error = assertThrows(VersionService.RunFailure.class, () -> service.create("user1", "test"));
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, error.status);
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
            var first = executor.submit(() -> service.create("user1", "first"));
            try {
                assertTrue(entered.await(5, java.util.concurrent.TimeUnit.SECONDS));
                assertEquals(HttpStatus.CONFLICT, assertThrows(VersionService.RunFailure.class,
                        () -> service.create("user1", "second")).status);
            } finally {
                release.countDown();
            }
            assertEquals("v1", first.get().version());
        }
    }

    @Test void timesOut() throws Exception {
        var service = service("sleep 10");
        assertEquals(HttpStatus.GATEWAY_TIMEOUT, assertThrows(VersionService.RunFailure.class,
                () -> service.create("user1", "test")).status);
    }
}
