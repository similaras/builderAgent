package com.rootdock.agent;

import com.rootdock.agent.jobs.JobBuilderService;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class VersionControllerTest {
    @Test void acceptsJobAndValidatesRequest() throws Exception {
        var service = mock(JobBuilderService.class);
        var id = UUID.randomUUID();
        var job = new JobBuilderService.Job(id, "user1", "QUEUED", null, null, null, null, null, null, null, null);
        when(service.submit("user1", "hello", null)).thenReturn(job);
        when(service.submit("user1", "hello", "v1")).thenReturn(job);
        when(service.get(id)).thenReturn(job);
        var mvc = MockMvcBuilders.standaloneSetup(new VersionController(service))
                .setControllerAdvice(new ApiErrors()).build();
        mvc.perform(post("/api/versions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":\"user1\",\"prompt\":\"hello\"}"))
                .andExpect(status().isAccepted()).andExpect(header().string("Location", "/api/jobs/" + id))
                .andExpect(jsonPath("$.status").value("QUEUED"))
                .andExpect(jsonPath("$.startedAt").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.result").doesNotHaveJsonPath());
        mvc.perform(get("/api/jobs/" + id)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id.toString()));
        mvc.perform(post("/api/versions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":\"../escape\",\"prompt\":\"hello\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/versions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":\"user1\",\"prompt\":\" \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/versions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":\"user1\",\"prompt\":\"hello\",\"fromVersion\":\"v1\"}"))
                .andExpect(status().isAccepted());
        mvc.perform(post("/api/versions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":\"user1\",\"prompt\":\"hello\",\"fromVersion\":\"../v1\"}"))
                .andExpect(status().isBadRequest());
        verify(service).submit("user1", "hello", null);
        verify(service).submit("user1", "hello", "v1");
    }
}
