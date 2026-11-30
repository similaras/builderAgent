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
        when(service.get(id, USER_ID.toString())).thenReturn(job);
        var projects = mock(ProjectService.class);
        var mvc = MockMvcBuilders.standaloneSetup(new VersionController(service, mock(VersionService.class), user, projects))
                .setControllerAdvice(new ApiErrors()).build();
        mvc.perform(post("/api/versions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"projectSlug\":\"mysite\",\"prompt\":\"hello\"}"))
                .andExpect(status().isAccepted()).andExpect(header().string("Location", "/api/jobs/" + id))
                .andExpect(jsonPath("$.status").value("QUEUED"))
                .andExpect(jsonPath("$.startedAt").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.result").doesNotHaveJsonPath());
        mvc.perform(get("/api/jobs/" + id)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id.toString()));
        UUID otherUser = UUID.randomUUID();
        when(user.getUserId()).thenReturn(otherUser);
        when(service.get(id, otherUser.toString())).thenThrow(new VersionService.RunFailure(org.springframework.http.HttpStatus.NOT_FOUND, "Job not found", null, null));
        mvc.perform(get("/api/jobs/" + id)).andExpect(status().isNotFound());
        verify(service).get(id, otherUser.toString());
        when(user.getUserId()).thenReturn(USER_ID);
        doThrow(new VersionService.RunFailure(org.springframework.http.HttpStatus.NOT_FOUND, "Project not found", null, null))
                .when(projects).requireOwner(USER_ID.toString(), "other-site");
        mvc.perform(post("/api/versions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"projectSlug\":\"other-site\",\"prompt\":\"hello\"}"))
                .andExpect(status().isNotFound());
        verify(service, never()).submit(anyString(), eq("other-site"), anyString(), any());
        mvc.perform(post("/api/versions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"projectSlug\":\"mysite\",\"prompt\":\" \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/versions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"projectSlug\":\"mysite\",\"prompt\":\"hello\",\"fromVersion\":\"v1\"}"))
                .andExpect(status().isAccepted());
        mvc.perform(post("/api/versions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"projectSlug\":\"mysite\",\"prompt\":\"hello\",\"fromVersion\":\"../v1\"}"))
                .andExpect(status().isBadRequest());
        verify(projects, times(2)).requireOwner(USER_ID.toString(), "mysite");
        verify(service).submit("11111111-1111-4111-8111-111111111111", "mysite", "hello", null);
        verify(service).submit("11111111-1111-4111-8111-111111111111", "mysite", "hello", "v1");
    }
}
