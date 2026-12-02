package com.rootdock.agent.project;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProjectRepository extends JpaRepository<ProjectEntity, String> {
    List<ProjectEntity> findByUserIdOrderByCreatedAtDescProjectSlugAsc(String userId);
    boolean existsByProjectSlugAndUserId(String projectSlug, String userId);
}
