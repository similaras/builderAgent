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
        assertEquals("v001", first.version());
        assertEquals(prompt, Files.readString(Path.of(first.workspace()).resolve("prompt.txt")));
        assertEquals("", Files.readString(Path.of(first.workspace()).resolve("stdin.txt")));
        Files.createDirectories(Path.of(first.workspace()).resolve("nested"));
        Files.writeString(Path.of(first.workspace()).resolve("nested/file.txt"), "original");
        var second = service.create("user2", "next");
        assertEquals("v002", second.version());
        assertEquals("original", Files.readString(Path.of(second.workspace()).resolve("nested/file.txt")));
        assertEquals(prompt, Files.readString(Path.of(first.workspace()).resolve("prompt.txt")));
        assertFalse(Files.exists(temporary.resolve("forbidden")));
    }

    @Test void keepsFailedVersionAndReturnsFailure() throws Exception {
        var service = service("exit 7");
        var error = assertThrows(VersionService.RunFailure.class, () -> service.create("user1", "test"));
        assertEquals(HttpStatus.BAD_GATEWAY, error.status);
        assertEquals("v001", error.version);
        assertTrue(Files.isDirectory(Path.of(error.workspace)));
        assertEquals("v002", assertThrows(VersionService.RunFailure.class, () -> service.create("user1", "retry")).version);
    }

    @Test void rejectsTraversalAndSymlinkUserDirectory() throws Exception {
        var service = service("exit 0");
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(VersionService.RunFailure.class,
                () -> service.create("../escape", "test")).status);
        Files.createDirectories(temporary.resolve("workspace"));
        Files.createSymbolicLink(temporary.resolve("workspace/user1"), temporary);
        assertThrows(VersionService.RunFailure.class, () -> service.create("user1", "test"));
        assertFalse(Files.exists(temporary.resolve("v001")));
    }

    @Test void continuesAfter999() throws Exception {
        var service = service("exit 0");
        Files.createDirectories(temporary.resolve("workspace/user1/v999"));
        assertEquals("v1000", service.create("user1", "test").version());
        assertEquals("v1001", service.create("user1", "test").version());
    }

    @Test void namesAndChecksCleanupForJobContainers() throws Exception {
        var service = service("if [ \"$1\" = ps ]; then exit 0; fi\n" +
                "[ \"$1 $2 $3 $4 $5 $6 $7\" = 'compose run --rm -T --name builder-job-test codex' ] || exit 9\n" +
                "printf '%s' \"$8\" > \"$WORKSPACE_PATH/prompt.txt\"\nprintf 'Agent response'");
        var result = service.create("user1", "hello", "builder-job-test");
        assertEquals("hello", Files.readString(Path.of(result.workspace()).resolve("prompt.txt")));
        assertEquals("Agent response", result.output());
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
            assertEquals("v001", first.get().version());
        }
    }

    @Test void timesOut() throws Exception {
        var service = service("sleep 10");
        assertEquals(HttpStatus.GATEWAY_TIMEOUT, assertThrows(VersionService.RunFailure.class,
                () -> service.create("user1", "test")).status);
    }
}
