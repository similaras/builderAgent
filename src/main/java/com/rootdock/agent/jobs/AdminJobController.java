package com.rootdock.agent.jobs;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/v1/jobs")
public class AdminJobController {
    private final JobBuilderService jobs;

    public AdminJobController(JobBuilderService jobs) { this.jobs = jobs; }

    @GetMapping
    public List<JobBuilderService.AdminJob> jobs() { return jobs.findAll(); }
}
