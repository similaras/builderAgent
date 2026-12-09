package com.rootdock.agent.project;

import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ProjectRepository extends JpaRepository<ProjectEntity, String> {
    List<ProjectEntity> findAllByOrderByCreatedAtDescProjectSlugAsc();
    @Query("""
            select p.projectSlug as projectSlug, p.userId as userId, p.projectName as projectName,
                   p.createdAt as createdAt, p.updatedAt as updatedAt, u.authEmail as authEmail
            from ProjectEntity p left join BuilderUser u on u.userId = p.userId
            order by p.createdAt desc, p.projectSlug asc
            """)
    List<AdminProjectView> findAllWithEmail();

    interface AdminProjectView {
        String getProjectSlug();
        String getUserId();
        String getProjectName();
        java.time.Instant getCreatedAt();
        java.time.Instant getUpdatedAt();
        String getAuthEmail();
    }
    List<ProjectEntity> findByUserIdOrderByCreatedAtDescProjectSlugAsc(String userId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ProjectEntity> findByProjectSlugAndUserId(String projectSlug, String userId);
    boolean existsByProjectSlugAndUserId(String projectSlug, String userId);
}
