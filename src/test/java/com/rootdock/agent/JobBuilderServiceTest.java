package com.rootdock.agent;

import com.rootdock.agent.common.exceptions.ValidationException;
import com.rootdock.agent.version.VersionService;

import com.rootdock.agent.jobs.JobBuilderDao;
import com.rootdock.agent.jobs.JobBuilderEntity;
import com.rootdock.agent.jobs.JobBuilderService;

import static org.junit.jupiter.api.Assertions.*;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

class JobBuilderServiceTest {
    @Test void submitsAndReadsJobWithoutExposingPrompt() {
        var dao = new FakeJobBuilderDao();
        var service = new JobBuilderService(dao, org.mockito.Mockito.mock(com.rootdock.agent.project.ProjectDao.class));
        var created = service.submit("user1", "mysite", "private prompt", "v1");

        assertEquals("user1", created.userId());
        assertEquals("QUEUED", created.status());
        assertEquals("v1", created.fromVersion());
        assertEquals(created, service.get(created.id(), "user1"));
        assertEquals("private prompt", dao.findByIdAndUserId(created.id(), "user1").orElseThrow().getPrompt());
        assertFalse(created.toString().contains("private prompt"));
        var failure = assertThrows(ValidationException.class, () -> service.get(created.id(), "other"));
        assertEquals(HttpStatus.NOT_FOUND, failure.getStatus());
    }

    @Test void missingJobReturnsNotFound() {
        var service = new JobBuilderService(new FakeJobBuilderDao(), org.mockito.Mockito.mock(com.rootdock.agent.project.ProjectDao.class));
        var failure = assertThrows(ValidationException.class, () -> service.get(UUID.randomUUID(), "user1"));
        assertEquals(HttpStatus.NOT_FOUND, failure.getStatus());
    }

    private static class FakeJobBuilderDao extends JobBuilderDao {
        private final Map<UUID, JobBuilderEntity> jobs = new HashMap<>();
        FakeJobBuilderDao() { super(null, null, null); }
        @Override public UUID insert(String userId, String projectSlug, String prompt, String fromVersion) {
            UUID id = UUID.randomUUID();
            var job = new JobBuilderEntity(userId, projectSlug, prompt, fromVersion);
            ReflectionTestUtils.setField(job, "id", id);
            jobs.put(id, job);
            return id;
        }
        @Override public Optional<JobBuilderEntity> findByIdAndUserId(UUID id, String userId) {
            return Optional.ofNullable(jobs.get(id)).filter(job -> job.getUserId().equals(userId));
        }
    }
}
