package com.rootdock.agent.project;

import com.rootdock.agent.version.VersionService;
import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProjectService {
    private final ProjectDao projects;
    private final VersionService versions;

    public ProjectService(ProjectDao projects, VersionService versions) {
        this.projects = projects;
        this.versions = versions;
    }

    @Transactional
    public VersionService.InitiatedVersion initiate(String userId, String projectSlug, String projectName, String cloneFrom) {
        if (projectSlug.equals("projects")) throw new VersionService.RunFailure(HttpStatus.BAD_REQUEST, "Reserved project slug", null, null);
        try {
            projects.insert(userId, projectSlug, projectName);
        } catch (DataIntegrityViolationException ex) {
            throw new VersionService.RunFailure(HttpStatus.CONFLICT, "Project slug already in use", null, null);
        }
        var result = versions.initiate(projectSlug, cloneFrom);
        return new VersionService.InitiatedVersion(userId, result.cloneFrom(), result.version(), projectSlug, projectName);
    }

    @Transactional(readOnly = true)
    public List<ProjectSummary> findByUserId(String userId) {
        return projects.findByUserId(userId).stream()
                .map(project -> new ProjectSummary(project.getProjectSlug(), project.getProjectName()))
                .toList();
    }

    public record ProjectSummary(String projectSlug, String projectName) {}

    public void requireOwner(String userId, String projectSlug) {
        if (!projects.belongsToUser(userId, projectSlug)) {
            throw new VersionService.RunFailure(HttpStatus.NOT_FOUND, "Project not found", null, null);
        }
    }
}
