package com.rootdock.agent.project;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "builder_projects", schema = "core")
public class ProjectEntity {
    @Id
    @Column(name = "project_slug", nullable = false, length = 63, updatable = false)
    private String projectSlug;

    @Column(name = "user_id", nullable = false, length = 64, updatable = false)
    private String userId;

    @Column(name = "project_name", nullable = false, length = 255)
    private String projectName;

    protected ProjectEntity() {}

    public ProjectEntity(String projectSlug, String userId, String projectName) {
        this.projectSlug = projectSlug;
        this.userId = userId;
        this.projectName = projectName;
    }

    public String getProjectSlug() { return projectSlug; }
    public String getProjectName() { return projectName; }
    public String getUserId() { return userId; }
}
