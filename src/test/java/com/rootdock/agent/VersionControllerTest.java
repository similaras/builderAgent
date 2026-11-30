package com.rootdock.agent;

import com.rootdock.agent.project.ProjectService;

import com.rootdock.agent.jobs.JobBuilderService;
import com.rootdock.agent.security.UserRequestScope;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class VersionControllerTest {
    private static final UUID USER_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    @Test void initializesProjectAndValidatesRequest() throws Exception {
        var user = mock(UserRequestScope.class);
        when(user.getUserId()).thenReturn(USER_ID);
        var versions = mock(VersionService.class);
        var projects = mock(ProjectService.class);
        when(projects.initiate("11111111-1111-4111-8111-111111111111", "mysite", "project1"))
                .thenReturn(new VersionService.InitiatedVersion("11111111-1111-4111-8111-111111111111", "project1", "v1", "mysite"));
        var mvc = MockMvcBuilders.standaloneSetup(new VersionController(mock(JobBuilderService.class), versions, user, projects))
                .setControllerAdvice(new ApiErrors()).build();
        mvc.perform(post("/api/versions/initiate").contentType(MediaType.APPLICATION_JSON)
                .content("{\"projectSlug\":\"mysite\",\"project\":\"project1\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.version").value("v1"));
        mvc.perform(post("/api/versions/initiate").contentType(MediaType.APPLICATION_JSON)
                .content("{\"projectSlug\":\"mysite\",\"project\":\"../project1\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.referenceId").isNotEmpty()).andExpect(jsonPath("$.messageArguments[0]").exists());
        verify(projects).initiate("11111111-1111-4111-8111-111111111111", "mysite", "project1");
        verifyNoMoreInteractions(projects);
    }
    @Test void acceptsJobAndValidatesRequest() throws Exception {
        var user = mock(UserRequestScope.class);
        when(user.getUserId()).thenReturn(USER_ID);
        var service = mock(JobBuilderService.class);
        var id = UUID.randomUUID();
        var job = new JobBuilderService.Job(id, "11111111-1111-4111-8111-111111111111", "mysite", "QUEUED", null, null, null, null, null, null, null, null);
        when(service.submit("11111111-1111-4111-8111-111111111111", "mysite", "hello", null)).thenReturn(job);
        when(service.submit("11111111-1111-4111-8111-111111111111", "mysite", "hello", "v1")).thenReturn(job);
        when(service.get(id)).thenReturn(job);
        var mvc = MockMvcBuilders.standaloneSetup(new VersionController(service, mock(VersionService.class), user, mock(ProjectService.class)))
                .setControllerAdvice(new ApiErrors()).build();
        mvc.perform(post("/api/versions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"projectSlug\":\"mysite\",\"userId\":\"11111111-1111-4111-8111-111111111111\",\"prompt\":\"hello\"}"))
                .andExpect(status().isAccepted()).andExpect(header().string("Location", "/api/jobs/" + id))
                .andExpect(jsonPath("$.status").value("QUEUED"))
                .andExpect(jsonPath("$.startedAt").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.result").doesNotHaveJsonPath());
        mvc.perform(get("/api/jobs/" + id)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id.toString()));
        when(user.getUserId()).thenReturn(UUID.randomUUID());
        mvc.perform(get("/api/jobs/" + id)).andExpect(status().isNotFound());
        when(user.getUserId()).thenReturn(USER_ID);
        mvc.perform(post("/api/versions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"projectSlug\":\"mysite\",\"userId\":\"22222222-2222-4222-8222-222222222222\",\"prompt\":\"hello\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/versions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"projectSlug\":\"mysite\",\"userId\":\"../escape\",\"prompt\":\"hello\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/versions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"projectSlug\":\"mysite\",\"userId\":\"11111111-1111-4111-8111-111111111111\",\"prompt\":\" \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/versions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"projectSlug\":\"mysite\",\"userId\":\"11111111-1111-4111-8111-111111111111\",\"prompt\":\"hello\",\"fromVersion\":\"v1\"}"))
                .andExpect(status().isAccepted());
        mvc.perform(post("/api/versions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"projectSlug\":\"mysite\",\"userId\":\"11111111-1111-4111-8111-111111111111\",\"prompt\":\"hello\",\"fromVersion\":\"../v1\"}"))
                .andExpect(status().isBadRequest());
        verify(service).submit("11111111-1111-4111-8111-111111111111", "mysite", "hello", null);
        verify(service).submit("11111111-1111-4111-8111-111111111111", "mysite", "hello", "v1");
    }
}
