package com.rootdock.agent.jobs;

import com.rootdock.agent.common.exceptions.ValidationException;
import com.rootdock.agent.version.VersionService;
import com.rootdock.agent.project.ProjectDao;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class JobBuilderService {
    private final JobBuilderDao jobDao;
    private final ProjectDao projects;

    public JobBuilderService(JobBuilderDao jobDao, ProjectDao projects) {
        this.jobDao = jobDao;
        this.projects = projects;
    }

    @Transactional
    public Job submit(String userId, String projectSlug, String prompt, String fromVersion) {
        projects.lockOwned(projectSlug, userId);
        return get(jobDao.insert(userId, projectSlug, prompt, fromVersion), userId);
    }

    public Job get(UUID id, String userId) {
        JobBuilderEntity entity = jobDao.findByIdAndUserId(id, userId).orElseThrow(() ->
                new ValidationException(HttpStatus.NOT_FOUND, "Job not found", null, null));
        return toJob(entity);
    }

    public List<Job> history(String projectSlug, String userId) {
        return jobDao.findHistory(projectSlug, userId).stream().map(JobBuilderService::toJob).toList();
    }

    @Transactional(readOnly = true)
    public List<AdminJob> findAll() {
        return jobDao.findAllWithEmail().stream().map(view -> {
            var entity = view.getJob();
            return new AdminJob(entity.getId(), entity.getUserId(), entity.getProjectSlug(),
                entity.getPrompt(), entity.getFromVersion(), entity.getStatus().name(), entity.getCreatedAt(), entity.getUpdatedAt(),
                entity.getStartedAt(), entity.getFinishedAt(), entity.getVersion(), entity.getWorkspace(), entity.getResult(),
                entity.getErrorMessage(), view.getAuthEmail());
        }).toList();
    }

    public record AdminJob(UUID id, String userId, String projectSlug, String prompt, String fromVersion, String status,
                           Instant createdAt, Instant updatedAt, Instant startedAt, Instant finishedAt, String version,
                           String workspace, String result, String errorMessage, String authEmail) {}

    private static Job toJob(JobBuilderEntity entity) {
        return new Job(entity.getId(), entity.getUserId(), entity.getProjectSlug(), entity.getStatus().name(), entity.getCreatedAt(),
                entity.getStartedAt(), entity.getFinishedAt(), entity.getFromVersion(), entity.getVersion(), entity.getWorkspace(), entity.getResult(), entity.getErrorMessage());
    }

    public record Job(UUID id, String userId, String projectSlug, String status, Instant createdAt, Instant startedAt,
                      Instant finishedAt, String fromVersion, String version, String workspace, String result, String errorMessage) {}
}
