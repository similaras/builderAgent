package com.rootdock.agent.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Entity
@Table(name = "user_token_order", schema = "core")
@EntityListeners(AuditingEntityListener.class)
public class UserTokenOrder {
    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "user_id", nullable = false, length = 64, updatable = false)
    private String userId;

    @Column(name = "order_number", nullable = false, length = 128, unique = true, updatable = false)
    private String orderNumber;

    @Column(nullable = false)
    private long tokens;

    @Column(nullable = false, length = 32)
    private String status;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected UserTokenOrder() {}

    public UserTokenOrder(String userId, String orderNumber, long tokens, String status) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.orderNumber = orderNumber;
        this.tokens = tokens;
        this.status = status;
    }

    public UUID getId() { return id; }
    public String getUserId() { return userId; }
    public String getOrderNumber() { return orderNumber; }
    public long getTokens() { return tokens; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
