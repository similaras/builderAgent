package com.rootdock.agent.project;

import jakarta.persistence.EntityManager;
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

    public boolean belongsToUser(String userId, String projectSlug) {
        return projects.existsByProjectSlugAndUserId(projectSlug, userId);
    }
}
