package com.rootdock.agent.project;

import com.rootdock.agent.common.exceptions.ValidationException;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.springframework.stereotype.Repository;

@Repository
public class ProjectDao {
    private final ProjectRepository projects;
    private final EntityManager entityManager;

    public ProjectDao(ProjectRepository projects, EntityManager entityManager) {
        this.projects = projects;
        this.entityManager = entityManager;
    }

    public void insert(String userId, String projectSlug, String projectName) {
        entityManager.persist(new ProjectEntity(projectSlug, userId, projectName));
        entityManager.flush();
    }

    public List<ProjectEntity> findByUserId(String userId) {
        return projects.findByUserIdOrderByCreatedAtDescProjectSlugAsc(userId);
    }

    public List<ProjectEntity> findAll() {
        return projects.findAllByOrderByCreatedAtDescProjectSlugAsc();
    }

    public List<ProjectRepository.AdminProjectView> findAllWithEmail() {
        return projects.findAllWithEmail();
    }

    public ProjectEntity lockOwned(String projectSlug, String userId) {
        return projects.findByProjectSlugAndUserId(projectSlug, userId).orElseThrow(() ->
                new com.rootdock.agent.common.exceptions.ValidationException(org.springframework.http.HttpStatus.NOT_FOUND, "Project not found", null, null));
    }

    public void delete(ProjectEntity project) {
        entityManager.remove(project);
        entityManager.flush();
    }

    public boolean belongsToUser(String userId, String projectSlug) {
        return projects.existsByProjectSlugAndUserId(projectSlug, userId);
    }
}
