package com.rootdock.agent.user;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserTokenBalanceRepository extends JpaRepository<UserTokenBalance, String> {
    @Query("""
            select b.userId as userId, b.balance as balance, b.createdAt as createdAt,
                   b.updatedAt as updatedAt, u.authEmail as authEmail
            from UserTokenBalance b left join BuilderUser u on u.userId = b.userId
            order by b.createdAt desc, b.userId asc
            """)
    List<AdminBalanceView> findAllWithEmail();

    interface AdminBalanceView {
        String getUserId();
        long getBalance();
        Instant getCreatedAt();
        Instant getUpdatedAt();
        String getAuthEmail();
    }
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update UserTokenBalance b set b.balance = :balance, b.updatedAt = :updatedAt where b.userId = :userId")
    int updateBalance(@Param("userId") String userId, @Param("balance") long balance, @Param("updatedAt") Instant updatedAt);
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
