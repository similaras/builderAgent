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
        Files.writeString(executable, "#!/bin/sh\n" +
                "finish() { status=$?; if [ \"$status\" = 0 ] && [ \"$1\" = compose ]; then " +
                "printf '%s\\n' '{\"type\":\"thread.started\",\"thread_id\":\"11111111-1111-4111-8111-111111111111\"}' '{\"type\":\"turn.completed\"}'; fi; }\n" +
                "trap 'finish \"$1\"' EXIT\n" + script + "\n");
        assertTrue(executable.toFile().setExecutable(true));
        var properties = new RunnerProperties(temporary.toString(), "workspace", executable.toString(), Duration.ofSeconds(2));
        return new VersionService(properties, new CodexRunner(properties));
    }

    @Test void createsCopiesAndPassesPromptAsOneArgument() throws Exception {
        var service = service("[ \"$1 $2 $3 $4 $5\" = 'compose run --rm -T codex' ] || exit 9\n" +
                "if [ \"$6\" = resume ]; then [ \"$7\" = 11111111-1111-4111-8111-111111111111 ] || exit 11; [ \"$8\" = --json ] || exit 12; task=$9; else [ \"$6\" = --json ] || exit 10; task=$7; fi\n" +
                "printf '%s' \"$task\" > \"$WORKSPACE_PATH/prompt.txt\"\nprintf '%s' \"$CODEX_HOME_PATH\" > \"$WORKSPACE_PATH/session-home.txt\"\ncat > \"$WORKSPACE_PATH/stdin.txt\"");
        String prompt = "hello 'quoted' $(touch forbidden)\nsecond line";
        var first = service.create("user2", prompt);
        assertEquals("v1", first.version());
        assertEquals("Agent instructions (apply to every task):\nInitial rules\n\nUser task:\n" + prompt,
                Files.readString(Path.of(first.workspace()).resolve("prompt.txt")));
        assertEquals("", Files.readString(Path.of(first.workspace()).resolve("stdin.txt")));
        assertEquals(temporary.resolve("workspace/user2/.codex-home").toString(),
                Files.readString(Path.of(first.workspace()).resolve("session-home.txt")));
        assertEquals("11111111-1111-4111-8111-111111111111", Files.readString(temporary.resolve("workspace/user2/.codex-session-id")));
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

    @Test void keepsFailedVersionAndReturnsFailure() throws Exception {
        var service = service("exit 7");
        var error = assertThrows(VersionService.RunFailure.class, () -> service.create("user1", "test"));
        assertEquals(HttpStatus.BAD_GATEWAY, error.status);
        assertEquals("v1", error.version);
        assertTrue(Files.isDirectory(Path.of(error.workspace)));
        assertEquals("v2", assertThrows(VersionService.RunFailure.class, () -> service.create("user1", "retry")).version);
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

    @Test void namesAndChecksCleanupForJobContainers() throws Exception {
        var service = service("if [ \"$1\" = ps ]; then exit 0; fi\n" +
                "[ \"$1 $2 $3 $4 $5 $6 $7 $8\" = 'compose run --rm -T --name builder-job-test codex --json' ] || exit 9\n" +
                "printf '%s' \"$9\" > \"$WORKSPACE_PATH/prompt.txt\"\nprintf '%s\\n' '{\"type\":\"item.completed\",\"item\":{\"type\":\"agent_message\",\"text\":\"Agent response\"}}'");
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

    @Test void keepsSessionStateSeparateForEachUser() throws Exception {
        var service = service("[ \"$6\" = --json ] || exit 9\nprintf '%s' \"$CODEX_HOME_PATH\" > \"$WORKSPACE_PATH/home.txt\"");
        var first = service.create("user1", "hello");
        var second = service.create("user2", "hello");
        assertEquals(temporary.resolve("workspace/user1/.codex-home").toString(),
                Files.readString(Path.of(first.workspace()).resolve("home.txt")));
        assertEquals(temporary.resolve("workspace/user2/.codex-home").toString(),
                Files.readString(Path.of(second.workspace()).resolve("home.txt")));
        assertTrue(Files.isRegularFile(temporary.resolve("workspace/user1/.codex-session-id")));
        assertTrue(Files.isRegularFile(temporary.resolve("workspace/user2/.codex-session-id")));
    }

    @Test void rejectsInvalidSavedSessionId() throws Exception {
        var service = service("exit 0");
        Files.createDirectories(temporary.resolve("workspace/user1"));
        Files.writeString(temporary.resolve("workspace/user1/.codex-session-id"), "not-a-uuid");
        var failure = assertThrows(VersionService.RunFailure.class, () -> service.create("user1", "hello"));
        assertEquals("Invalid saved Codex session ID", failure.getMessage());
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
