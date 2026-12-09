package com.rootdock.agent.version;

import com.rootdock.agent.project.ProjectService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/v1/versions")
public class AdminVersionController {
    private final ProjectService projects;

    public AdminVersionController(ProjectService projects) { this.projects = projects; }

    @GetMapping("/projects")
    public List<ProjectService.AdminProjectResponse> projects() { return projects.findAll(); }
}
