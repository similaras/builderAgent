package com.rootdock.agent.jobs;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JobBuilderRepository extends JpaRepository<JobBuilderEntity, UUID> {
}
