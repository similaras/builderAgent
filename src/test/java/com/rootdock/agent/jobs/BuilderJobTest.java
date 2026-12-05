package com.rootdock.agent.jobs;

import static org.junit.jupiter.api.Assertions.*;
import com.rootdock.agent.version.CodexRunner;
import com.rootdock.agent.version.VersionService;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Optional;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class BuilderJobTest {
    @Test void schedulesOnlyUpToConfiguredLimitAndStartsWaitingWorkLater() throws Exception {
        var dao = new FakeDao();
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var versions = new VersionService(null, null) {
            @Override public Result create(String projectSlug, String prompt, String containerName, String fromVersion,
                                           java.util.function.Consumer<String> recordSource) {
                assertEquals("v1", fromVersion);
                recordSource.accept("v1");
                started.countDown();
                try {
                    if (!release.await(3, TimeUnit.SECONDS)) throw new IllegalStateException("test timed out");
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(exception);
                }
                return new Result(projectSlug, "v1", "/workspace", "DONE", "Agent response", true);
            }
        };
        var completion = org.mockito.Mockito.mock(JobCompletionService.class);
        org.mockito.Mockito.doAnswer(invocation -> {
            assertEquals("Agent response", invocation.getArgument(4));
            if (dao.completed.incrementAndGet() == 1) dao.firstDone.countDown();
            else dao.secondDone.countDown();
            return null;
        }).when(completion).complete(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyBoolean());
        var scheduler = new BuilderJob(dao, versions, new CodexRunner(null), completion, org.mockito.Mockito.mock(com.rootdock.agent.version.VersionScreenshotService.class), 1);
        try {
            scheduler.run();
            assertTrue(started.await(2, TimeUnit.SECONDS));
            scheduler.run();
            assertEquals(1, dao.claims.get());
            release.countDown();
            assertTrue(dao.firstDone.await(2, TimeUnit.SECONDS));
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
            while (dao.claims.get() < 2 && System.nanoTime() < deadline) {
                scheduler.run();
                Thread.yield();
            }
            assertEquals(2, dao.claims.get());
            assertTrue(dao.secondDone.await(2, TimeUnit.SECONDS));
        } finally {
            release.countDown();
            scheduler.stop();
        }
    }

    private static class FakeDao extends JobBuilderDao {
        final Queue<PendingJob> jobs = new ArrayDeque<>(List.of(
                new PendingJob(UUID.randomUUID(), "user1", "site1", "one", "v1"),
                new PendingJob(UUID.randomUUID(), "user2", "site2", "two", "v1")));
        final AtomicInteger claims = new AtomicInteger();
        final AtomicInteger completed = new AtomicInteger();
        final CountDownLatch firstDone = new CountDownLatch(1);
        final CountDownLatch secondDone = new CountDownLatch(1);

        FakeDao() { super(null, null, null); }
        @Override public WorkerLock acquireWorkerLock() {
            var statement = (PreparedStatement) Proxy.newProxyInstance(getClass().getClassLoader(),
                    new Class<?>[]{PreparedStatement.class}, (proxy, method, args) -> {
                        if (method.getName().equals("execute")) return true;
                        return null;
                    });
            var connection = (Connection) Proxy.newProxyInstance(getClass().getClassLoader(),
                    new Class<?>[]{Connection.class}, (proxy, method, args) -> switch (method.getName()) {
                        case "isValid" -> true;
                        case "prepareStatement" -> statement;
                        default -> null;
                    });
            return new WorkerLock(connection);
        }
        @Override public List<UUID> findRunningIds() { return List.of(); }
        @Override public Optional<PendingJob> claimNext() {
            PendingJob job = jobs.poll();
            if (job != null) claims.incrementAndGet();
            return Optional.ofNullable(job);
        }
        @Override public void recordSourceVersion(UUID id, String fromVersion) {
            assertEquals("v1", fromVersion);
        }
    }
}
