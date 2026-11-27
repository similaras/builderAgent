package com.rootdock.agent;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Comparator;
import java.util.function.Consumer;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class VersionService {
    private final RunnerProperties properties;
    private final CodexRunner runner;
    private final ConcurrentHashMap<String, UserLock> locks = new ConcurrentHashMap<>();

    public VersionService(RunnerProperties properties, CodexRunner runner) {
        this.properties = properties;
        this.runner = runner;
    }

    public Result create(String userId, String prompt) {
        return create(userId, prompt, null);
    }

    public Result create(String userId, String prompt, String containerName) {
        return create(userId, prompt, containerName, null);
    }

    public Result create(String userId, String prompt, String containerName, String fromVersion) {
        return create(userId, prompt, containerName, fromVersion, source -> {});
    }

    public Result create(String userId, String prompt, String containerName, String fromVersion,
                         Consumer<String> recordSource) {
        if (userId == null || !userId.matches("[A-Za-z0-9][A-Za-z0-9_-]{0,63}")
                || prompt == null || prompt.isBlank() || prompt.length() > 32000 || prompt.indexOf('\0') >= 0) {
            throw new RunFailure(HttpStatus.BAD_REQUEST, "Invalid userId or prompt", null, null);
        }
        if (fromVersion != null && (fromVersion.length() > 32 || !fromVersion.matches("v[0-9]+"))) {
            throw new RunFailure(HttpStatus.BAD_REQUEST, "Invalid fromVersion", null, null);
        }
        UserLock entry = locks.compute(userId, (key, current) -> {
            if (current == null) current = new UserLock();
            current.references.incrementAndGet();
            return current;
        });
        if (!entry.lock.tryLock()) {
            releaseReference(userId, entry);
            throw new RunFailure(HttpStatus.CONFLICT, "Another version is being created; retry later", null, null);
        }
        String version = null;
        Path destination = null;
        try {
            Path root = properties.workspacePath();
            Files.createDirectories(root);
            Path user = root.resolve(userId);
            if (Files.isSymbolicLink(user)) throw new IOException("User directory must not be a symbolic link");
            Files.createDirectories(user);
            Path previous;
            try (var directories = Files.list(user)) {
                previous = directories.filter(path -> Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS))
                        .filter(path -> path.getFileName().toString().matches("v[0-9]+"))
                        .max(Comparator.comparingInt(VersionService::versionNumber)).orElse(null);
            }
            Path source = previous;
            if (fromVersion != null) {
                source = user.resolve(fromVersion);
                if (!Files.isDirectory(source, LinkOption.NOFOLLOW_LINKS)) {
                    throw new RunFailure(HttpStatus.NOT_FOUND, "Source version not found", null, null);
                }
            }
            if (source != null) recordSource.accept(source.getFileName().toString());
            int number = previous == null ? 1 : Math.addExact(versionNumber(previous), 1);
            version = "v" + number;
            destination = user.resolve(version);
            Files.createDirectory(destination);
            if (source != null) copy(source, destination);
            String output = containerName == null ? runner.run(destination, prompt) : runner.run(destination, prompt, containerName);
            return new Result(userId, version, destination.toString(), "DONE", output);
        } catch (RunFailure exception) {
            throw new RunFailure(exception.status, exception.getMessage(), version,
                    destination == null ? null : destination.toString());
        } catch (IOException | ArithmeticException | NumberFormatException exception) {
            throw new RunFailure(HttpStatus.INTERNAL_SERVER_ERROR, "Could not prepare version workspace", version,
                    destination == null ? null : destination.toString());
        } finally {
            entry.lock.unlock();
            releaseReference(userId, entry);
        }
    }

    private void releaseReference(String userId, UserLock entry) {
        locks.compute(userId, (key, current) -> entry.references.decrementAndGet() == 0 ? null : current);
    }

    private static class UserLock {
        final ReentrantLock lock = new ReentrantLock();
        final AtomicInteger references = new AtomicInteger();
    }

    private static int versionNumber(Path path) {
        return Integer.parseInt(path.getFileName().toString().substring(1));
    }

    private static void copy(Path source, Path target) throws IOException {
        Files.walkFileTree(source, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attributes) throws IOException {
                Files.createDirectories(target.resolve(source.relativize(directory)));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                Files.copy(file, target.resolve(source.relativize(file)), LinkOption.NOFOLLOW_LINKS);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    public record Result(String userId, String version, String workspace, String status, String output) {}

    public static class RunFailure extends RuntimeException {
        final HttpStatus status;
        final String version;
        final String workspace;
        public RunFailure(HttpStatus status, String message, String version, String workspace) {
            super(message);
            this.status = status;
            this.version = version;
            this.workspace = workspace;
        }

        public String getVersion() { return version; }
        public String getWorkspace() { return workspace; }
    }
}
