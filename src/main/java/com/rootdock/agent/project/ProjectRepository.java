package com.rootdock.agent.project;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ProjectRepository extends JpaRepository<ProjectEntity, String> {
    boolean existsByProjectSlugAndUserId(String projectSlug, String userId);
}
