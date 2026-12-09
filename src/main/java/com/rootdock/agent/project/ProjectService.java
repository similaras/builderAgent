package com.rootdock.agent.project;

import com.rootdock.agent.common.exceptions.ValidationException;
import com.rootdock.agent.version.VersionService;
import com.rootdock.agent.version.VersionScreenshotService;
import com.rootdock.agent.jobs.JobBuilderDao;
import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProjectService {
    private final ProjectDao projects;
    private final VersionService versions;
    private final JobBuilderDao jobs;
    private final VersionScreenshotService screenshots;

    public ProjectService(ProjectDao projects, VersionService versions, JobBuilderDao jobs, VersionScreenshotService screenshots) {
        this.projects = projects;
        this.versions = versions;
        this.jobs = jobs;
        this.screenshots = screenshots;
    }

    @Transactional
    public VersionService.InitiatedVersion initiate(String userId, String projectSlug, String projectName, String cloneFrom) {
        if (!ProjectSlug.isValid(projectSlug)) throw new ValidationException(HttpStatus.BAD_REQUEST, ProjectSlug.MESSAGE, null, null);
        try {
            projects.insert(userId, projectSlug, projectName);
        } catch (DataIntegrityViolationException ex) {
            throw new ValidationException(HttpStatus.CONFLICT, "Project slug already in use", null, null);
        }
        var result = versions.initiate(projectSlug, cloneFrom);
        versions.cleanupInitializedProjectOnRollback(projectSlug);
        screenshots.capture(projectSlug, result.version());
        return new VersionService.InitiatedVersion(userId, result.cloneFrom(), result.version(), projectSlug, projectName);
    }

    @Transactional(readOnly = true)
    public List<ProjectSummary> findByUserId(String userId) {
        return projects.findByUserId(userId).stream()
                .map(project -> new ProjectSummary(project.getProjectSlug(), project.getProjectName()))
                .toList();
    }

    public record ProjectSummary(String projectSlug, String projectName) {}

    @Transactional(readOnly = true)
    public List<AdminProjectResponse> findAll() {
        return projects.findAllWithEmail().stream()
                .map(project -> new AdminProjectResponse(project.getProjectSlug(), project.getUserId(), project.getProjectName(),
                        project.getCreatedAt(), project.getUpdatedAt(), project.getAuthEmail()))
                .toList();
    }

    public record AdminProjectResponse(String projectSlug, String userId, String projectName,
                                       java.time.Instant createdAt, java.time.Instant updatedAt, String authEmail) {}

    @Transactional
    public void delete(String userId, String projectSlug) {
        if (!ProjectSlug.isValid(projectSlug)) throw new ValidationException(HttpStatus.BAD_REQUEST, ProjectSlug.MESSAGE, null, null);
        var project = projects.lockOwned(projectSlug, userId);
        jobs.deleteProjectJobs(projectSlug, userId);
        versions.stageWorkspaceDeletion(projectSlug);
        projects.delete(project);
    }

    public void requireOwner(String userId, String projectSlug) {
        if (!projects.belongsToUser(userId, projectSlug)) {
            throw new ValidationException(HttpStatus.NOT_FOUND, "Project not found", null, null);
        }
    }
}
