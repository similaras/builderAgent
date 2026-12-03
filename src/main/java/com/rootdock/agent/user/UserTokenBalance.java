package com.rootdock.agent.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Entity
@Table(name = "user_token_balance", schema = "core")
@EntityListeners(AuditingEntityListener.class)
public class UserTokenBalance {
    @Id
    @Column(name = "user_id", nullable = false, length = 64, updatable = false)
    private String userId;
    @Column(nullable = false)
    private long balance;
    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected UserTokenBalance() {}
    public UserTokenBalance(String userId, long balance) { this.userId = userId; this.balance = balance; }
    public String getUserId() { return userId; }
    public long getBalance() { return balance; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
