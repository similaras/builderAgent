package com.rootdock.agent.user;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserTokenBalanceRepository extends JpaRepository<UserTokenBalance, String> {
    @Modifying(flushAutomatically = true)
    @Query("update UserTokenBalance b set b.balance = b.balance + :amount, b.updatedAt = :updatedAt where b.userId = :userId")
    int add(@Param("userId") String userId, @Param("amount") long amount, @Param("updatedAt") java.time.Instant updatedAt);
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update UserTokenBalance b set b.balance = b.balance - :amount, b.updatedAt = :updatedAt where b.userId = :userId")
    int charge(@Param("userId") String userId, @Param("amount") long amount, @Param("updatedAt") java.time.Instant updatedAt);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update UserTokenBalance b set b.balance = b.balance - :amount, b.updatedAt = :updatedAt where b.userId = :userId and b.balance >= :amount")
    int deduct(@Param("userId") String userId, @Param("amount") long amount, @Param("updatedAt") java.time.Instant updatedAt);
}
