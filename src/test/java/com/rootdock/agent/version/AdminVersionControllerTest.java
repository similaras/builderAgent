package com.rootdock.agent.version;

import com.rootdock.agent.project.ProjectService;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AdminVersionControllerTest {
    @Test void returnsAllProjectFields() throws Exception {
        var projects = mock(ProjectService.class);
        var created = Instant.parse("2026-01-01T10:00:00Z");
        var updated = Instant.parse("2026-01-02T10:00:00Z");
        when(projects.findAll()).thenReturn(List.of(new ProjectService.AdminProjectResponse("site", "user-1", "Site", created, updated, "user@example.com")));
        var mvc = MockMvcBuilders.standaloneSetup(new AdminVersionController(projects)).build();
        mvc.perform(get("/api/admin/v1/versions/projects"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].projectSlug").value("site"))
                .andExpect(jsonPath("$[0].userId").value("user-1"))
                .andExpect(jsonPath("$[0].projectName").value("Site"))
                .andExpect(jsonPath("$[0].authEmail").value("user@example.com"))
                .andExpect(jsonPath("$[0].createdAt").exists())
                .andExpect(jsonPath("$[0].updatedAt").exists());
        verify(projects).findAll();
    }
}
