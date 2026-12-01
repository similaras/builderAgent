package com.rootdock.agent.project;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import com.fasterxml.jackson.annotation.JsonIgnore;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Entity
@Table(name = "builder_projects", schema = "core")
@EntityListeners(AuditingEntityListener.class)
public class ProjectEntity {
    @Id
    @Column(name = "project_slug", nullable = false, length = 63, updatable = false)
    private String projectSlug;

    @Column(name = "user_id", nullable = false, length = 64, updatable = false)
    private String userId;

    @Column(name = "project_name", nullable = false, length = 255)
    private String projectName;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    @JsonIgnore
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    @JsonIgnore
    private Instant updatedAt;

    protected ProjectEntity() {}

    public ProjectEntity(String projectSlug, String userId, String projectName) {
        this.projectSlug = projectSlug;
        this.userId = userId;
        this.projectName = projectName;
    }

    public String getProjectSlug() { return projectSlug; }
    public String getProjectName() { return projectName; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public String getUserId() { return userId; }
}
