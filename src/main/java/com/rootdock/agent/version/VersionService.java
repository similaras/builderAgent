package com.rootdock.agent.version;

import com.rootdock.agent.common.exceptions.ValidationException;
import com.rootdock.agent.project.ProjectSlug;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Comparator;
import java.util.List;
import java.math.BigInteger;
import java.util.function.Consumer;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class VersionService {
    private final RunnerProperties properties;
    private final CodexRunner runner;
    private final ConcurrentHashMap<String, ProjectLock> locks = new ConcurrentHashMap<>();

    public VersionService(RunnerProperties properties, CodexRunner runner) {
        this.properties = properties;
        this.runner = runner;
    }

    public InitializedProject initiate(String projectSlug, String cloneFrom) {
        if (!ProjectSlug.isValid(projectSlug) || cloneFrom == null || !cloneFrom.matches("[A-Za-z0-9][A-Za-z0-9_-]{0,63}")) {
            throw new ValidationException(HttpStatus.BAD_REQUEST, "Invalid projectSlug or cloneFrom", null, null);
        }
        ProjectLock entry = acquireProjectLock(projectSlug);
        Path staging = null;
        Path createdProject = null;
        try {
            Path root = properties.workspacePath();
            Path projects = root.resolve("projects");
            Path source = projects.resolve(cloneFrom);
            if (Files.isSymbolicLink(projects) || !Files.isDirectory(source, LinkOption.NOFOLLOW_LINKS)) {
                throw new ValidationException(HttpStatus.NOT_FOUND, "Project not found", null, null);
            }
            Path projectDirectory = root.resolve(projectSlug);
            Files.createDirectory(projectDirectory);
            createdProject = projectDirectory;
            staging = Files.createTempDirectory(projectDirectory, ".init-");
            copyProject(source, staging);
            if (staging.getFileSystem().supportedFileAttributeViews().contains("posix")) {
                Files.setPosixFilePermissions(staging, PosixFilePermissions.fromString("rwxr-xr-x"));
            }
            Files.move(staging, projectDirectory.resolve("v1"));
            staging = null;
            updateLatest(projectDirectory, "v1");
            createdProject = null;
            return new InitializedProject(projectSlug, cloneFrom, "v1");
        } catch (FileAlreadyExistsException exception) {
            throw new ValidationException(HttpStatus.CONFLICT, "Project already has a version", null, null);
        } catch (IOException exception) {
            throw new ValidationException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not initialize version workspace", null, null);
        } finally {
            if (staging != null) {
                try (var paths = Files.walk(staging)) {
                    paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                        try { Files.deleteIfExists(path); } catch (IOException ignored) { }
                    });
                } catch (IOException ignored) { }
            }
            if (createdProject != null) {
                try { Files.deleteIfExists(createdProject); } catch (IOException ignored) { }
            }
            entry.lock.unlock();
            releaseReference(projectSlug, entry);
        }
    }

    public Result create(String projectSlug, String prompt) {
        return create(projectSlug, prompt, null);
    }

    public Result create(String projectSlug, String prompt, String containerName) {
        return create(projectSlug, prompt, containerName, null);
    }

    public Result create(String projectSlug, String prompt, String containerName, String fromVersion) {
        return create(projectSlug, prompt, containerName, fromVersion, source -> {});
    }

    public Result create(String projectSlug, String prompt, String containerName, String fromVersion,
                         Consumer<String> recordSource) {
        if (!ProjectSlug.isValid(projectSlug)
                || (prompt == null || prompt.isBlank()) && fromVersion == null
                || prompt != null && (prompt.length() > 32000 || prompt.indexOf('\0') >= 0)) {
            throw new ValidationException(HttpStatus.BAD_REQUEST, "Invalid projectSlug or prompt", null, null);
        }
        if (fromVersion != null && (fromVersion.length() > 32 || !fromVersion.matches("v[0-9]+"))) {
            throw new ValidationException(HttpStatus.BAD_REQUEST, "Invalid fromVersion", null, null);
        }
        ProjectLock entry = acquireProjectLock(projectSlug);
        String version = null;
        Path destination = null;
        try {
            Path root = properties.workspacePath();
            Files.createDirectories(root);
            Path projectDirectory = root.resolve(projectSlug);
            if (Files.isSymbolicLink(projectDirectory)) throw new IOException("Project directory must not be a symbolic link");
            Files.createDirectories(projectDirectory);
            Path previous;
            try (var directories = Files.list(projectDirectory)) {
                previous = directories.filter(path -> Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS))
                        .filter(path -> path.getFileName().toString().matches("v[0-9]+"))
                        .max(Comparator.comparingInt(VersionService::versionNumber)).orElse(null);
            }
            Path source = previous;
            if (fromVersion != null) {
                source = projectDirectory.resolve(fromVersion);
                if (!Files.isDirectory(source, LinkOption.NOFOLLOW_LINKS)) {
                    throw new ValidationException(HttpStatus.NOT_FOUND, "Source version not found", null, null);
                }
            }
            if (source != null) recordSource.accept(source.getFileName().toString());
            int number = previous == null ? 1 : Math.addExact(versionNumber(previous), 1);
            version = "v" + number;
            destination = projectDirectory.resolve(version);
            Files.createDirectory(destination);
            if (source != null) copy(source, destination);
            boolean runContainer = shouldRunContainer(prompt, fromVersion);
            String output = !runContainer ? "Restored from " + fromVersion
                    : containerName == null ? runner.run(destination, prompt) : runner.run(destination, prompt, containerName);
            updateLatest(projectDirectory, version);
            return new Result(projectSlug, version, destination.toString(), "DONE", output, runContainer);
        } catch (ValidationException exception) {
            throw new ValidationException(exception.getStatus(), exception.getMessage(), version,
                    destination == null ? null : destination.toString());
        } catch (IOException | ArithmeticException | NumberFormatException exception) {
            throw new ValidationException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not prepare version workspace", version,
                    destination == null ? null : destination.toString());
        } finally {
            entry.lock.unlock();
            releaseReference(projectSlug, entry);
        }
    }

    public List<String> history(String projectSlug) {
        if (!ProjectSlug.isValid(projectSlug)) {
            throw new ValidationException(HttpStatus.BAD_REQUEST, ProjectSlug.MESSAGE, null, null);
        }
        Path directory = properties.workspacePath().resolve(projectSlug);
        if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) {
            throw new ValidationException(HttpStatus.NOT_FOUND, "Project workspace not found", null, null);
        }
        try (var paths = Files.list(directory)) {
            return paths.filter(path -> Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS))
                    .map(path -> path.getFileName().toString())
                    .filter(name -> name.matches("v[0-9]+"))
                    .sorted(Comparator.comparing((String name) -> new BigInteger(name.substring(1))).reversed()
                            .thenComparing(Comparator.naturalOrder()))
                    .toList();
        } catch (IOException ex) {
            throw new ValidationException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not read project versions", null, null);
        }
    }

    public void cleanupInitializedProjectOnRollback(String projectSlug) {
        if (!ProjectSlug.isValid(projectSlug)) throw new ValidationException(HttpStatus.BAD_REQUEST, ProjectSlug.MESSAGE, null, null);
        if (!TransactionSynchronizationManager.isSynchronizationActive()) throw new IllegalStateException("Transaction required");
        Path directory = properties.workspacePath().resolve(projectSlug);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCompletion(int status) {
                if (status == STATUS_COMMITTED) return;
                try {
                    if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) return;
                    Files.walkFileTree(directory, new SimpleFileVisitor<>() {
                        @Override public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                            Files.delete(file); return FileVisitResult.CONTINUE;
                        }
                        @Override public FileVisitResult postVisitDirectory(Path dir, IOException error) throws IOException {
                            if (error != null) throw error;
                            Files.delete(dir); return FileVisitResult.CONTINUE;
                        }
                    });
                } catch (IOException ex) {
                    System.getLogger(VersionService.class.getName()).log(System.Logger.Level.ERROR,
                            "Could not clean up initialized project workspace: " + directory, ex);
                }
            }
        });
    }

    public void stageWorkspaceDeletion(String projectSlug) {
        if (!ProjectSlug.isValid(projectSlug)) throw new ValidationException(HttpStatus.BAD_REQUEST, ProjectSlug.MESSAGE, null, null);
        if (!TransactionSynchronizationManager.isSynchronizationActive()) throw new IllegalStateException("Transaction required");
        Path directory = properties.workspacePath().resolve(projectSlug);
        Path deletedDirectory = properties.workspacePath().resolve("deleted");
        Path staged = deletedDirectory.resolve(projectSlug + "-" + java.util.UUID.randomUUID());
        try {
            if (!Files.exists(directory, LinkOption.NOFOLLOW_LINKS)) return;
            if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Invalid project directory");
            Files.createDirectories(deletedDirectory);
            if (!Files.isDirectory(deletedDirectory, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Invalid deleted directory");
            Files.move(directory, staged, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException ex) {
            throw new ValidationException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not prepare project workspace deletion", null, null);
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCompletion(int status) {
                if (status == STATUS_COMMITTED) return;
                try { Files.move(staged, directory, StandardCopyOption.ATOMIC_MOVE); }
                catch (IOException ex) {
                    System.getLogger(VersionService.class.getName()).log(System.Logger.Level.ERROR,
                            "Could not restore project workspace: " + staged, ex);
                }
            }
        });
    }

    private ProjectLock acquireProjectLock(String projectSlug) {
        ProjectLock entry = locks.compute(projectSlug, (key, current) -> {
            if (current == null) current = new ProjectLock();
            current.references.incrementAndGet();
            return current;
        });
        if (!entry.lock.tryLock()) {
            releaseReference(projectSlug, entry);
            throw new ValidationException(HttpStatus.CONFLICT, "Another version is being created; retry later", null, null);
        }
        return entry;
    }

    private void releaseReference(String projectSlug, ProjectLock entry) {
        locks.compute(projectSlug, (key, current) -> entry.references.decrementAndGet() == 0 ? null : current);
    }

    private static class ProjectLock {
        final ReentrantLock lock = new ReentrantLock();
        final AtomicInteger references = new AtomicInteger();
    }

    private static int versionNumber(Path path) {
        return Integer.parseInt(path.getFileName().toString().substring(1));
    }

    private static void updateLatest(Path projectDirectory, String version) throws IOException {
        Path temporary = projectDirectory.resolve(".latest-" + java.util.UUID.randomUUID());
        try {
            Files.createSymbolicLink(temporary, Path.of(version));
            Files.move(temporary, projectDirectory.resolve("latest"), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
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

    private static void copyProject(Path source, Path target) throws IOException {
        Files.walkFileTree(source, new SimpleFileVisitor<>() {
            @Override public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attributes) throws IOException {
                Files.createDirectories(target.resolve(source.relativize(directory)));
                return FileVisitResult.CONTINUE;
            }
            @Override public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                if (attributes.isSymbolicLink()) throw new IOException("Project must not contain symbolic links");
                Files.copy(file, target.resolve(source.relativize(file)));
                return FileVisitResult.CONTINUE;
            }
        });
    }

    public record InitializedProject(String projectSlug, String cloneFrom, String version) {}

    public record InitiatedVersion(String userId, String cloneFrom, String version, String projectSlug, String projectName) {}

    public static boolean shouldRunContainer(String prompt, String fromVersion) {
        return !(fromVersion != null && (prompt == null || prompt.isBlank()));
    }

    public record Result(String projectSlug, String version, String workspace, String status, String output, boolean containerExecuted) {}

}
