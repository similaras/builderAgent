package com.rootdock.agent.user;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BuilderUserRepository extends JpaRepository<BuilderUser, String> {
    Optional<BuilderUser> findByUserId(String userId);
}
