package com.rootdock.agent;

import com.rootdock.agent.jobs.JobBuilderService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class VersionController {
    private final JobBuilderService jobs;
    private final VersionService versions;

    public VersionController(JobBuilderService jobs, VersionService versions) { this.jobs = jobs; this.versions = versions; }

    @PostMapping("/api/versions/initiate")
    public ResponseEntity<VersionService.InitiatedVersion> initiate(@Valid @RequestBody InitiateRequest request) {
        return ResponseEntity.status(201).body(versions.initiate(request.userId(), request.project()));
    }

    @PostMapping("/api/versions")
    public ResponseEntity<AcceptedJob> create(@Valid @RequestBody Request request) {
        var job = jobs.submit(request.userId(), request.prompt(), request.fromVersion());
        var response = new AcceptedJob(job.id(), job.userId(), job.status(), job.createdAt());
        return ResponseEntity.accepted().location(URI.create("/api/jobs/" + job.id())).body(response);
    }

    @GetMapping("/api/jobs/{id}")
    public JobBuilderService.Job get(@PathVariable UUID id) { return jobs.get(id); }

    public record AcceptedJob(UUID id, String userId, String status, Instant createdAt) {}

    public record Request(
            @NotBlank @Pattern(regexp = "(?!(?i:projects)$)[A-Za-z0-9][A-Za-z0-9_-]{0,63}") String userId,
            @NotBlank @Size(max = 32000) @Pattern(regexp = "[^\\x00]*") String prompt,
            @Size(max = 32) @Pattern(regexp = "v[0-9]+") String fromVersion) {}

    public record InitiateRequest(
            @NotBlank @Pattern(regexp = "(?!(?i:projects)$)[A-Za-z0-9][A-Za-z0-9_-]{0,63}") String userId,
            @NotBlank @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]{0,63}") String project) {}
}
