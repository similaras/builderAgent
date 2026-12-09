package com.rootdock.agent.project;

import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProjectRepository extends JpaRepository<ProjectEntity, String> {
    List<ProjectEntity> findAllByOrderByCreatedAtDescProjectSlugAsc();
    List<ProjectEntity> findByUserIdOrderByCreatedAtDescProjectSlugAsc(String userId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ProjectEntity> findByProjectSlugAndUserId(String projectSlug, String userId);
    boolean existsByProjectSlugAndUserId(String projectSlug, String userId);
}
