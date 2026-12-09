package com.rootdock.agent.jobs;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AdminJobControllerTest {
    @Test void returnsAllFields() throws Exception {
        var jobs = mock(JobBuilderService.class);
        var id = UUID.randomUUID();
        var now = Instant.parse("2026-01-01T10:00:00Z");
        when(jobs.findAll()).thenReturn(List.of(new JobBuilderService.AdminJob(id, "user-1", "site", "prompt", "v1",
                "DONE", now, now, now, now, "v2", "/workspace", "result", "error", "user@example.com")));
        var mvc = MockMvcBuilders.standaloneSetup(new AdminJobController(jobs)).build();
        mvc.perform(get("/api/admin/v1/jobs")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id.toString()))
                .andExpect(jsonPath("$[0].userId").value("user-1"))
                .andExpect(jsonPath("$[0].authEmail").value("user@example.com"))
                .andExpect(jsonPath("$[0].projectSlug").value("site"))
                .andExpect(jsonPath("$[0].prompt").value("prompt"))
                .andExpect(jsonPath("$[0].fromVersion").value("v1"))
                .andExpect(jsonPath("$[0].status").value("DONE"))
                .andExpect(jsonPath("$[0].createdAt").exists())
                .andExpect(jsonPath("$[0].updatedAt").exists())
                .andExpect(jsonPath("$[0].startedAt").exists())
                .andExpect(jsonPath("$[0].finishedAt").exists())
                .andExpect(jsonPath("$[0].version").value("v2"))
                .andExpect(jsonPath("$[0].workspace").value("/workspace"))
                .andExpect(jsonPath("$[0].result").value("result"))
                .andExpect(jsonPath("$[0].errorMessage").value("error"));
    }
}
