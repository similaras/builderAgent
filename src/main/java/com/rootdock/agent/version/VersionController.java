package com.rootdock.agent.version;

import com.rootdock.agent.common.exceptions.ValidationException;
import com.rootdock.agent.project.ProjectService;
import com.rootdock.agent.user.UserTokenBalanceService;
import com.rootdock.agent.project.ProjectSlug;

import com.rootdock.agent.jobs.JobBuilderService;
import com.rootdock.agent.security.UserRequestScope;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Instant;
import java.util.UUID;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class VersionController {
    private final JobBuilderService jobs;
    private final VersionService versions;
    private final UserRequestScope userRequestScope;
    private final ProjectService projects;
    private final UserTokenBalanceService balances;

    public VersionController(JobBuilderService jobs, VersionService versions, UserRequestScope userRequestScope, ProjectService projects, UserTokenBalanceService balances) {
        this.jobs = jobs;
        this.versions = versions;
        this.userRequestScope = userRequestScope;
        this.projects = projects;
        this.balances = balances;
    }

    @PostMapping("/api/v1/versions/initiate")
    public ResponseEntity<VersionService.InitiatedVersion> initiate(@Valid @RequestBody InitiateRequest request) {
        String userId = userRequestScope.getUserId().toString();
        return ResponseEntity.status(201).body(projects.initiate(userId, request.projectSlug(), request.projectName(), request.cloneFrom()));
    }

    @PostMapping("/api/v1/versions/create")
    public ResponseEntity<AcceptedJob> create(@Valid @RequestBody Request request) {
        String userId = userRequestScope.getUserId().toString();
        balances.requirePositiveBalance(userId);
        projects.requireOwner(userId, request.projectSlug());
        var job = jobs.submit(userId, request.projectSlug(), request.prompt() == null ? "" : request.prompt(), request.fromVersion());
        var response = new AcceptedJob(job.id(), job.userId(), job.projectSlug(), job.status(), job.createdAt());
        return ResponseEntity.accepted().location(URI.create("/api/v1/jobs/" + job.id())).body(response);
    }

    @GetMapping("/api/v1/versions/history/{projectSlug}")
    public List<String> getHistory(@PathVariable String projectSlug) {
        if (!ProjectSlug.isValid(projectSlug)) {
            throw new ValidationException(org.springframework.http.HttpStatus.BAD_REQUEST, ProjectSlug.MESSAGE, null, null);
        }
        projects.requireOwner(userRequestScope.getUserId().toString(), projectSlug);
        return versions.history(projectSlug);
    }

    @DeleteMapping("/api/v1/versions/projects/{projectSlug}")
    @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void deleteProject(@PathVariable String projectSlug) {
        projects.delete(userRequestScope.getUserId().toString(), projectSlug);
    }

    @GetMapping("/api/v1/versions/projects")
    public List<ProjectService.ProjectSummary> getProjects() {
        return projects.findByUserId(userRequestScope.getUserId().toString());
    }

    @GetMapping("/api/v1/jobs/history/{projectSlug}")
    public List<JobBuilderService.Job> getJobHistory(@PathVariable String projectSlug) {
        if (!ProjectSlug.isValid(projectSlug)) {
            throw new ValidationException(org.springframework.http.HttpStatus.BAD_REQUEST, ProjectSlug.MESSAGE, null, null);
        }
        String userId = userRequestScope.getUserId().toString();
        projects.requireOwner(userId, projectSlug);
        return jobs.history(projectSlug, userId);
    }

    @GetMapping("/api/v1/jobs/{id}")
    public JobBuilderService.Job get(@PathVariable UUID id) {
        return jobs.get(id, userRequestScope.getUserId().toString());
    }

    public record AcceptedJob(UUID id, String userId, String projectSlug, String status, Instant createdAt) {}

    public record Request(
            @NotBlank @Pattern(regexp = ProjectSlug.PATTERN, message = ProjectSlug.MESSAGE) String projectSlug,
            @Size(max = 32000) @Pattern(regexp = "[^\\x00]*") String prompt,
            @Size(max = 32) @Pattern(regexp = "v[0-9]+") String fromVersion) {
        @AssertTrue(message = "prompt or fromVersion is required")
        public boolean isPromptOrFromVersionPresent() {
            return (prompt != null && !prompt.isBlank()) || fromVersion != null;
        }
    }

    public record InitiateRequest(
            @NotBlank @Size(max = 255) String projectName,
            @NotBlank @Pattern(regexp = ProjectSlug.PATTERN, message = ProjectSlug.MESSAGE) String projectSlug,
            @NotBlank @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]{0,63}") String cloneFrom) {}
}
