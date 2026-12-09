package com.rootdock.agent.jobs;

import java.util.UUID;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface JobBuilderRepository extends JpaRepository<JobBuilderEntity, UUID> {
    List<JobBuilderEntity> findAllByOrderByCreatedAtDescIdDesc();
    @Query("""
            select j as job, u.authEmail as authEmail
            from JobBuilderEntity j left join BuilderUser u on u.userId = j.userId
            order by j.createdAt desc, j.id desc
            """)
    List<AdminJobView> findAllWithEmail();

    interface AdminJobView {
        JobBuilderEntity getJob();
        String getAuthEmail();
    }
    List<JobBuilderEntity> findByProjectSlugAndUserIdOrderByCreatedAtDescIdDesc(String projectSlug, String userId);
    Optional<JobBuilderEntity> findByIdAndUserId(UUID id, String userId);
}
