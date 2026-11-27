package com.rootdock.agent.jobs;

import com.rootdock.agent.VersionService;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class JobBuilderService {
    private final JobBuilderDao jobDao;

    public JobBuilderService(JobBuilderDao jobDao) {
        this.jobDao = jobDao;
    }

    public Job submit(String userId, String prompt) {
        return get(jobDao.insert(userId, prompt));
    }

    public Job get(UUID id) {
        JobBuilderEntity entity = jobDao.findById(id).orElseThrow(() ->
                new VersionService.RunFailure(HttpStatus.NOT_FOUND, "Job not found", null, null));
        return new Job(entity.getId(), entity.getUserId(), entity.getStatus().name(), entity.getCreatedAt(),
                entity.getStartedAt(), entity.getFinishedAt(), entity.getVersion(), entity.getWorkspace(), entity.getResult(), entity.getErrorMessage());
    }

    public record Job(UUID id, String userId, String status, Instant createdAt, Instant startedAt,
                      Instant finishedAt, String version, String workspace, String result, String errorMessage) {}
}
