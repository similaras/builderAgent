package com.rootdock.agent.jobs;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Entity
@Table(name = "builder_jobs", schema = "core")
@EntityListeners(AuditingEntityListener.class)
public class JobBuilderEntity {
    @Id
    @GeneratedValue
    @UuidGenerator
    private UUID id;

    @Column(name = "user_id", nullable = false, length = 64)
    private String userId;

    @Column(name = "project_slug", length = 63)
    private String projectSlug;

    @Column(nullable = false, columnDefinition = "text")
    private String prompt;

    @Column(name = "from_version", length = 32)
    private String fromVersion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private JobStatus status;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    @JsonIgnore
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    @JsonIgnore
    private Instant updatedAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    @Column(length = 32)
    private String version;

    @Column(columnDefinition = "text")
    private String workspace;

    @Column(columnDefinition = "text")
    private String result;

    @Column(name = "error_message", columnDefinition = "text")
    private String errorMessage;

    protected JobBuilderEntity() {}

    public JobBuilderEntity(String userId, String projectSlug, String prompt, String fromVersion) {
        this.userId = userId;
        this.projectSlug = projectSlug;
        this.prompt = prompt;
        this.fromVersion = fromVersion;
        this.status = JobStatus.QUEUED;
    }

    public UUID getId() { return id; }
    public String getUserId() { return userId; }
    public String getProjectSlug() { return projectSlug; }
    public String getPrompt() { return prompt; }
    public String getFromVersion() { return fromVersion; }
    public JobStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getFinishedAt() { return finishedAt; }
    public String getVersion() { return version; }
    public String getWorkspace() { return workspace; }
    public String getResult() { return result; }
    public String getErrorMessage() { return errorMessage; }
}
