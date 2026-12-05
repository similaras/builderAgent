package com.rootdock.agent.user;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.List;

public interface UserTokenOrderRepository extends JpaRepository<UserTokenOrder, UUID> {
    boolean existsByOrderNumber(String orderNumber);
    Optional<UserTokenOrder> findByOrderNumberAndUserId(String orderNumber, String userId);
    List<UserTokenOrder> findAllByStatus(String status);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from UserTokenOrder o where o.id = :id")
    Optional<UserTokenOrder> findByIdForUpdate(@Param("id") UUID id);
}
