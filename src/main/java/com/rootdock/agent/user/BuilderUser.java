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
@Table(name = "builder_users", schema = "core")
@EntityListeners(AuditingEntityListener.class)
public class BuilderUser {
    @Id
    @Column(nullable = false, length = 64, updatable = false)
    private String id;

    @Column(name = "user_id", nullable = false, unique = true, length = 64, updatable = false)
    private String userId;

    @Column(name = "auth_email", length = 254)
    private String authEmail;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected BuilderUser() {}

    public BuilderUser(String userId, String authEmail) {
        this.id = userId;
        this.userId = userId;
        this.authEmail = authEmail;
    }

    public String getId() { return id; }
    public String getUserId() { return userId; }
    public String getAuthEmail() { return authEmail; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setAuthEmail(String authEmail) { this.authEmail = authEmail; }
}
