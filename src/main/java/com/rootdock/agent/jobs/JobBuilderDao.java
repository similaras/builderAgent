package com.rootdock.agent.jobs;

import com.rootdock.agent.common.exceptions.ValidationException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JobBuilderDao {
    private static final long WORKER_LOCK = 0x4275696c646572L;
    private final JobBuilderRepository repository;
    private final JdbcTemplate jdbc;
    private final DataSource dataSource;

    public JobBuilderDao(JobBuilderRepository repository, JdbcTemplate jdbc, DataSource dataSource) {
        this.repository = repository;
        this.jdbc = jdbc;
        this.dataSource = dataSource;
    }

    public UUID insert(String userId, String projectSlug, String prompt, String fromVersion) {
        return repository.saveAndFlush(new JobBuilderEntity(userId, projectSlug, prompt, fromVersion)).getId();
    }

    public Optional<JobBuilderEntity> findByIdAndUserId(UUID id, String userId) {
        return repository.findByIdAndUserId(id, userId);
    }

    public List<JobBuilderEntity> findHistory(String projectSlug, String userId) {
        return repository.findByProjectSlugAndUserIdOrderByCreatedAtDescIdDesc(projectSlug, userId);
    }

    public List<JobBuilderEntity> findAll() {
        return repository.findAllByOrderByCreatedAtDescIdDesc();
    }

    public List<JobBuilderRepository.AdminJobView> findAllWithEmail() {
        return repository.findAllWithEmail();
    }

    public void deleteProjectJobs(String projectSlug, String userId) {
        var statuses = jdbc.queryForList("SELECT status FROM builder_jobs WHERE project_slug=? AND user_id=? FOR UPDATE", String.class, projectSlug, userId);
        if (statuses.stream().anyMatch(status -> status.equals("QUEUED") || status.equals("RUNNING"))) {
            throw new com.rootdock.agent.common.exceptions.ValidationException(org.springframework.http.HttpStatus.CONFLICT, "Project has queued or running jobs", null, null);
        }
        jdbc.update("DELETE FROM builder_jobs WHERE project_slug=? AND user_id=?", projectSlug, userId);
    }

    public List<UUID> findRunningIds() {
        return jdbc.query("SELECT id FROM builder_jobs WHERE status = 'RUNNING'", (rs, row) -> rs.getObject(1, UUID.class));
    }

    public Optional<PendingJob> claimNext() {
        // One statement claims a job atomically; PostgreSQL RETURNING avoids a second read.
        var jobs = jdbc.query("""
                UPDATE builder_jobs SET status='RUNNING', started_at=CURRENT_TIMESTAMP, updated_at=CURRENT_TIMESTAMP
                WHERE id=(SELECT j.id FROM builder_jobs j WHERE j.status='QUEUED'
                  AND NOT EXISTS (SELECT 1 FROM builder_jobs running WHERE running.project_slug=j.project_slug AND running.status='RUNNING')
                  ORDER BY j.created_at, j.id LIMIT 1 FOR UPDATE SKIP LOCKED)
                RETURNING id, user_id, project_slug, prompt, from_version
                """, (rs, row) -> new PendingJob(rs.getObject("id", UUID.class), rs.getString("user_id"), rs.getString("project_slug"), rs.getString("prompt"), rs.getString("from_version")));
        return jobs.stream().findFirst();
    }

    public int complete(UUID id, String userId, String version, String workspace, String result) {
        return jdbc.update("UPDATE builder_jobs SET status='DONE', finished_at=CURRENT_TIMESTAMP, updated_at=CURRENT_TIMESTAMP, version=?, workspace=?, result=? WHERE id=? AND user_id=? AND status='RUNNING'",
                version, workspace, result, id, userId);
    }

    public void recordSourceVersion(UUID id, String fromVersion) {
        jdbc.update("UPDATE builder_jobs SET from_version=?, updated_at=CURRENT_TIMESTAMP WHERE id=?",
                fromVersion, id);
    }

    public void fail(UUID id, String version, String workspace, String message) {
        jdbc.update("UPDATE builder_jobs SET status='FAILED', finished_at=CURRENT_TIMESTAMP, updated_at=CURRENT_TIMESTAMP, version=?, workspace=?, error_message=? WHERE id=?",
                version, workspace, message, id);
    }

    public void failInterrupted(UUID id) {
        jdbc.update("UPDATE builder_jobs SET status='FAILED', finished_at=CURRENT_TIMESTAMP, updated_at=CURRENT_TIMESTAMP, error_message=? WHERE id=? AND status='RUNNING'",
                "Worker restarted during execution", id);
    }

    public WorkerLock acquireWorkerLock() throws SQLException {
        Connection connection = dataSource.getConnection();
        try {
            try (var statement = connection.prepareStatement("SELECT pg_try_advisory_lock(?)")) {
                statement.setLong(1, WORKER_LOCK);
                try (var result = statement.executeQuery()) {
                    if (!result.next() || !result.getBoolean(1)) throw new IllegalStateException("Another job worker is already running");
                }
            }
            return new WorkerLock(connection);
        } catch (SQLException | RuntimeException exception) {
            try { connection.close(); } catch (SQLException closeError) { exception.addSuppressed(closeError); }
            throw exception;
        }
    }

    public record PendingJob(UUID id, String userId, String projectSlug, String prompt, String fromVersion) {}

    public static final class WorkerLock implements AutoCloseable {
        private final Connection connection;

        WorkerLock(Connection connection) { this.connection = connection; }

        public boolean isValid() throws SQLException { return connection.isValid(5); }

        @Override
        public void close() throws SQLException {
            try (var statement = connection.prepareStatement("SELECT pg_advisory_unlock(?)")) {
                statement.setLong(1, WORKER_LOCK);
                statement.execute();
            } finally {
                connection.close();
            }
        }
    }
}
