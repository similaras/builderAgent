package com.rootdock.agent.jobs;

import com.rootdock.agent.common.exceptions.ValidationException;
import com.rootdock.agent.version.CodexRunner;
import com.rootdock.agent.version.VersionService;
import com.rootdock.agent.version.VersionScreenshotService;
import jakarta.annotation.PreDestroy;
import java.sql.SQLException;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class BuilderJob {
    private final JobBuilderDao jobDao;
    private final VersionService versions;
    private final CodexRunner runner;
    private final JobCompletionService completion;
    private final VersionScreenshotService screenshots;
    private final ExecutorService executor;
    private final Semaphore slots;
    private final AtomicBoolean stopped = new AtomicBoolean();
    private JobBuilderDao.WorkerLock workerLock;
    private boolean recovered;

    public BuilderJob(JobBuilderDao jobDao, VersionService versions, CodexRunner runner, JobCompletionService completion, VersionScreenshotService screenshots,
            @Value("${runner.max-concurrent-jobs:3}") int concurrency) {
        if (concurrency < 1 || concurrency > 100) throw new IllegalArgumentException("Invalid job worker limit");
        this.jobDao = jobDao;
        this.versions = versions;
        this.runner = runner;
        this.completion = completion;
        this.screenshots = screenshots;
        this.executor = Executors.newFixedThreadPool(concurrency);
        this.slots = new Semaphore(concurrency);
    }

    @Scheduled(fixedDelayString = "${runner.job-poll-interval:2s}")
    public synchronized void run() {
        if (stopped.get()) return;
        try {
            prepareWorker();
            while (!stopped.get() && slots.tryAcquire()) {
                try {
                    var pending = jobDao.claimNext();
                    if (pending.isEmpty()) {
                        slots.release();
                        return;
                    }
                    executor.execute(() -> execute(pending.get()));
                } catch (RuntimeException exception) {
                    slots.release();
                    throw exception;
                }
            }
        } catch (Exception exception) {
            if (workerLock != null) {
                // A lost worker lock or unknown container state must not admit new jobs.
                stopped.set(true);
                System.getLogger(getClass().getName()).log(System.Logger.Level.ERROR, "Job scheduler stopped", exception);
            } else {
                System.getLogger(getClass().getName()).log(System.Logger.Level.WARNING, "Cannot acquire job worker lock; retrying later", exception);
            }
        }
    }

    private void prepareWorker() throws SQLException {
        if (workerLock == null) workerLock = jobDao.acquireWorkerLock();
        if (!workerLock.isValid()) throw new IllegalStateException("Job worker lock connection was lost");
        if (!recovered) {
            for (UUID id : jobDao.findRunningIds()) {
                if (!runner.removeContainer(containerName(id))) throw new IllegalStateException("Cannot remove interrupted job container " + id);
                jobDao.failInterrupted(id);
            }
            recovered = true;
        }
    }

    private void execute(JobBuilderDao.PendingJob job) {
        try {
            if (job.projectSlug() == null) {
                jobDao.fail(job.id(), null, null, "Legacy job has no project slug; submit it again");
                return;
            }
            var result = versions.create(job.projectSlug(), job.prompt(), containerName(job.id()), job.fromVersion(),
                    source -> jobDao.recordSourceVersion(job.id(), source));
            screenshots.capture(job.projectSlug(), result.version());
            completion.complete(job.id(), job.userId(), result.version(), result.workspace(), result.output(),
                    result.containerExecuted());
        } catch (ValidationException failure) {
            try {
                jobDao.fail(job.id(), failure.getVersion(), failure.getWorkspace(), failure.getMessage());
            } catch (RuntimeException exception) {
                stopOnError(exception);
            }
        } catch (RuntimeException failure) {
            stopOnError(failure);
        } finally {
            slots.release();
        }
    }

    private void stopOnError(RuntimeException failure) {
        stopped.set(true);
        System.getLogger(getClass().getName()).log(System.Logger.Level.ERROR,
                "Job scheduler stopped; container state must be checked", failure);
    }

    static String containerName(UUID id) { return "builder-job-" + id; }

    @PreDestroy
    public synchronized void stop() {
        stopped.set(true);
        executor.shutdownNow();
        try {
            if (!executor.awaitTermination(45, TimeUnit.SECONDS)) {
                System.getLogger(getClass().getName()).log(System.Logger.Level.ERROR, "Job workers did not stop before shutdown");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
        if (workerLock != null) {
            try { workerLock.close(); }
            catch (SQLException exception) {
                System.getLogger(getClass().getName()).log(System.Logger.Level.WARNING, "Could not close job worker lock", exception);
            }
        }
    }
}
