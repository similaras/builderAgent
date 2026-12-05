package com.rootdock.agent.user;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserTokenOrderRepository extends JpaRepository<UserTokenOrder, UUID> {
    boolean existsByOrderNumber(String orderNumber);
    Optional<UserTokenOrder> findByOrderNumberAndUserId(String orderNumber, String userId);
}
