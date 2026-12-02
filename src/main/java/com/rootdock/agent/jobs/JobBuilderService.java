package com.rootdock.agent.jobs;

import com.rootdock.agent.version.VersionService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class JobBuilderService {
    private final JobBuilderDao jobDao;

    public JobBuilderService(JobBuilderDao jobDao) {
        this.jobDao = jobDao;
    }

    public Job submit(String userId, String projectSlug, String prompt, String fromVersion) {
        return get(jobDao.insert(userId, projectSlug, prompt, fromVersion), userId);
    }

    public Job get(UUID id, String userId) {
        JobBuilderEntity entity = jobDao.findByIdAndUserId(id, userId).orElseThrow(() ->
                new VersionService.RunFailure(HttpStatus.NOT_FOUND, "Job not found", null, null));
        return toJob(entity);
    }

    public List<Job> history(String projectSlug, String userId) {
        return jobDao.findHistory(projectSlug, userId).stream().map(JobBuilderService::toJob).toList();
    }

    private static Job toJob(JobBuilderEntity entity) {
        return new Job(entity.getId(), entity.getUserId(), entity.getProjectSlug(), entity.getStatus().name(), entity.getCreatedAt(),
                entity.getStartedAt(), entity.getFinishedAt(), entity.getFromVersion(), entity.getVersion(), entity.getWorkspace(), entity.getResult(), entity.getErrorMessage());
    }

    public record Job(UUID id, String userId, String projectSlug, String status, Instant createdAt, Instant startedAt,
                      Instant finishedAt, String fromVersion, String version, String workspace, String result, String errorMessage) {}
}
