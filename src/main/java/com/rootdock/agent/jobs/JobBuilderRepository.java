package com.rootdock.agent.jobs;

import java.util.UUID;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JobBuilderRepository extends JpaRepository<JobBuilderEntity, UUID> {
    Optional<JobBuilderEntity> findByIdAndUserId(UUID id, String userId);
}
