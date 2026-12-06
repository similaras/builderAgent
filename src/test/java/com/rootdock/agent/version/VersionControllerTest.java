package com.rootdock.agent.version;

import com.rootdock.agent.conf.ApiErrors;
import com.rootdock.agent.user.UserTokenBalanceService;
import com.rootdock.agent.common.exceptions.ValidationException;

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
    @Test void listsProjectsForAuthenticatedUser() throws Exception {
        var user = mock(UserRequestScope.class);
        when(user.getUserId()).thenReturn(USER_ID);
        var projects = mock(ProjectService.class);
        when(projects.findByUserId(USER_ID.toString())).thenReturn(java.util.List.of(
                new ProjectService.ProjectSummary("my-site", "Mano svetainė")));
        var mvc = MockMvcBuilders.standaloneSetup(new VersionController(mock(JobBuilderService.class), mock(VersionService.class), user, projects, mock(UserTokenBalanceService.class)))
                .setControllerAdvice(new ApiErrors()).build();
        mvc.perform(get("/api/v1/versions/projects").param("userId", UUID.randomUUID().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].projectSlug").value("my-site"))
                .andExpect(jsonPath("$[0].projectName").value("Mano svetainė"));
        verify(projects).findByUserId(USER_ID.toString());
    }
    @Test void allowsDigitsInProjectSlug() throws Exception {
        var user = mock(UserRequestScope.class);
        when(user.getUserId()).thenReturn(USER_ID);
        var projects = mock(ProjectService.class);
        when(projects.initiate(USER_ID.toString(), "1-site-2", "Name", "project1"))
                .thenReturn(new VersionService.InitiatedVersion(USER_ID.toString(), "project1", "v1", "1-site-2", "Name"));
        var mvc = MockMvcBuilders.standaloneSetup(new VersionController(mock(JobBuilderService.class), mock(VersionService.class), user, projects, mock(UserTokenBalanceService.class)))
                .setControllerAdvice(new ApiErrors()).build();
        mvc.perform(post("/api/v1/versions/initiate").contentType(MediaType.APPLICATION_JSON)
                .content("{\"projectSlug\":\"1-site-2\",\"projectName\":\"Name\",\"cloneFrom\":\"project1\"}"))
                .andExpect(status().isCreated());
        verify(projects).initiate(USER_ID.toString(), "1-site-2", "Name", "project1");
    }
    @Test void rejectsInvalidProjectSlugs() throws Exception {
        var user = mock(UserRequestScope.class);
        when(user.getUserId()).thenReturn(USER_ID);
        var projects = mock(ProjectService.class);
        var jobs = mock(JobBuilderService.class);
        var mvc = MockMvcBuilders.standaloneSetup(new VersionController(jobs, mock(VersionService.class), user, projects, mock(UserTokenBalanceService.class)))
                .setControllerAdvice(new ApiErrors()).build();
        for (String slug : java.util.List.of("Site", "site_name", "-site", "site-", "a".repeat(64))) {
            mvc.perform(post("/api/v1/versions/initiate").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"projectSlug\":\"" + slug + "\",\"projectName\":\"Name\",\"cloneFrom\":\"project1\"}"))
                    .andExpect(status().isBadRequest());
            mvc.perform(post("/api/v1/versions/create").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"projectSlug\":\"" + slug + "\",\"prompt\":\"hello\"}"))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(projects, jobs);
    }
    @Test void historyChecksOwnershipBeforeReadingVersions() throws Exception {
        var user = mock(UserRequestScope.class);
        when(user.getUserId()).thenReturn(USER_ID);
        var projects = mock(ProjectService.class);
        var versions = mock(VersionService.class);
        when(versions.history("my-site")).thenReturn(java.util.List.of("v10", "v2", "v1"));
        doThrow(new ValidationException(org.springframework.http.HttpStatus.NOT_FOUND, "Project not found", null, null))
                .when(projects).requireOwner(USER_ID.toString(), "other-site");
        var mvc = MockMvcBuilders.standaloneSetup(new VersionController(mock(JobBuilderService.class), versions, user, projects, mock(UserTokenBalanceService.class)))
                .setControllerAdvice(new ApiErrors()).build();
        mvc.perform(get("/api/v1/versions/history/my-site"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0]").value("v10"));
        mvc.perform(get("/api/v1/versions/history/other-site"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/versions/history/SITE1"))
                .andExpect(status().isBadRequest());
        verify(versions, never()).history("other-site");
        verify(projects).requireOwner(USER_ID.toString(), "my-site");
    }
    @Test void jobHistoryRequiresProjectOwnership() throws Exception {
        var user = mock(UserRequestScope.class);
        when(user.getUserId()).thenReturn(USER_ID);
        var projects = mock(ProjectService.class);
        var jobs = mock(JobBuilderService.class);
        var job = new JobBuilderService.Job(UUID.randomUUID(), USER_ID.toString(), "my-site", "DONE", java.time.Instant.now(), null, null, null, "v1", null, "done", null);
        when(jobs.history("my-site", USER_ID.toString())).thenReturn(java.util.List.of(job));
        doThrow(new ValidationException(org.springframework.http.HttpStatus.NOT_FOUND, "Project not found", null, null))
                .when(projects).requireOwner(USER_ID.toString(), "other-site");
        var mvc = MockMvcBuilders.standaloneSetup(new VersionController(jobs, mock(VersionService.class), user, projects, mock(UserTokenBalanceService.class)))
                .setControllerAdvice(new ApiErrors()).build();
        mvc.perform(get("/api/v1/jobs/history/my-site"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(job.id().toString()));
        mvc.perform(get("/api/v1/jobs/history/other-site")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/jobs/history/BAD1")).andExpect(status().isBadRequest());
        verify(jobs, never()).history(eq("other-site"), anyString());
        verify(projects).requireOwner(USER_ID.toString(), "my-site");
    }
    @Test void exhaustedBalanceStopsVersionCreation() throws Exception {
        var user = mock(UserRequestScope.class);
        when(user.getUserId()).thenReturn(USER_ID);
        var balances = mock(UserTokenBalanceService.class);
        var projects = mock(ProjectService.class);
        var jobs = mock(JobBuilderService.class);
        doThrow(new ValidationException("TOKEN_EXCEEDED", "Token balance exceeded")).when(balances).requirePositiveBalance(USER_ID.toString());
        var mvc = MockMvcBuilders.standaloneSetup(new VersionController(jobs, mock(VersionService.class), user, projects, balances))
                .setControllerAdvice(new ApiErrors()).build();
        mvc.perform(post("/api/v1/versions/create").contentType(MediaType.APPLICATION_JSON)
                .content("{\"projectSlug\":\"mysite\",\"prompt\":\"hello\"}"))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("TOKEN_EXCEEDED"));
        verifyNoInteractions(projects, jobs);
    }
    @Test void deletesOnlyAsAuthenticatedUser() throws Exception {
        var user = mock(UserRequestScope.class);
        when(user.getUserId()).thenReturn(USER_ID);
        var projects = mock(ProjectService.class);
        var mvc = MockMvcBuilders.standaloneSetup(new VersionController(mock(JobBuilderService.class), mock(VersionService.class), user, projects, mock(UserTokenBalanceService.class)))
                .setControllerAdvice(new ApiErrors()).build();
        mvc.perform(delete("/api/v1/versions/projects/my-site")).andExpect(status().isNoContent());
        verify(projects).delete(USER_ID.toString(), "my-site");
    }
    @Test void acceptsCopyWithEmptyPrompt() throws Exception {
        var user = mock(UserRequestScope.class);
        when(user.getUserId()).thenReturn(USER_ID);
        var jobs = mock(JobBuilderService.class);
        var job = new JobBuilderService.Job(UUID.randomUUID(), USER_ID.toString(), "mysite", "QUEUED", null, null, null, "v1", null, null, null, null);
        when(jobs.submit(USER_ID.toString(), "mysite", "", "v1")).thenReturn(job);
        var mvc = MockMvcBuilders.standaloneSetup(new VersionController(jobs, mock(VersionService.class), user, mock(ProjectService.class), mock(UserTokenBalanceService.class)))
                .setControllerAdvice(new ApiErrors()).build();
        mvc.perform(post("/api/v1/versions/create").contentType(MediaType.APPLICATION_JSON)
                .content("{\"projectSlug\":\"mysite\",\"fromVersion\":\"v1\"}"))
                .andExpect(status().isAccepted());
        verify(jobs).submit(USER_ID.toString(), "mysite", "", "v1");
    }
    @Test void initializesProjectAndValidatesRequest() throws Exception {
        var user = mock(UserRequestScope.class);
        when(user.getUserId()).thenReturn(USER_ID);
        var versions = mock(VersionService.class);
        var projects = mock(ProjectService.class);
        when(projects.initiate("11111111-1111-4111-8111-111111111111", "mysite", "Mano svetainė", "project1"))
                .thenReturn(new VersionService.InitiatedVersion("11111111-1111-4111-8111-111111111111", "project1", "v1", "mysite", "Mano svetainė"));
        var mvc = MockMvcBuilders.standaloneSetup(new VersionController(mock(JobBuilderService.class), versions, user, projects, mock(UserTokenBalanceService.class)))
                .setControllerAdvice(new ApiErrors()).build();
        mvc.perform(post("/api/v1/versions/initiate").contentType(MediaType.APPLICATION_JSON)
                .content("{\"projectSlug\":\"mysite\",\"projectName\":\"Mano svetainė\",\"cloneFrom\":\"project1\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.version").value("v1"))
                .andExpect(jsonPath("$.cloneFrom").value("project1"))
                .andExpect(jsonPath("$.projectName").value("Mano svetainė"))
                .andExpect(jsonPath("$.project").doesNotHaveJsonPath());
        mvc.perform(post("/api/v1/versions/initiate").contentType(MediaType.APPLICATION_JSON)
                .content("{\"projectSlug\":\"mysite\",\"projectName\":\"Mano svetainė\",\"cloneFrom\":\"../project1\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.referenceId").isNotEmpty()).andExpect(jsonPath("$.messageArguments[0]").exists());
        mvc.perform(post("/api/v1/versions/initiate").contentType(MediaType.APPLICATION_JSON)
                .content("{\"projectSlug\":\"mysite\",\"cloneFrom\":\"project1\"}"))
                .andExpect(status().isBadRequest());
        verify(projects).initiate("11111111-1111-4111-8111-111111111111", "mysite", "Mano svetainė", "project1");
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
        var mvc = MockMvcBuilders.standaloneSetup(new VersionController(service, mock(VersionService.class), user, projects, mock(UserTokenBalanceService.class)))
                .setControllerAdvice(new ApiErrors()).build();
        mvc.perform(post("/api/v1/versions/create").contentType(MediaType.APPLICATION_JSON)
                .content("{\"projectSlug\":\"mysite\",\"prompt\":\"hello\"}"))
                .andExpect(status().isAccepted()).andExpect(header().string("Location", "/api/v1/jobs/" + id))
                .andExpect(jsonPath("$.status").value("QUEUED"))
                .andExpect(jsonPath("$.startedAt").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.result").doesNotHaveJsonPath());
        mvc.perform(get("/api/v1/jobs/" + id)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id.toString()));
        UUID otherUser = UUID.randomUUID();
        when(user.getUserId()).thenReturn(otherUser);
        when(service.get(id, otherUser.toString())).thenThrow(new ValidationException(org.springframework.http.HttpStatus.NOT_FOUND, "Job not found", null, null));
        mvc.perform(get("/api/v1/jobs/" + id)).andExpect(status().isNotFound());
        verify(service).get(id, otherUser.toString());
        when(user.getUserId()).thenReturn(USER_ID);
        doThrow(new ValidationException(org.springframework.http.HttpStatus.NOT_FOUND, "Project not found", null, null))
                .when(projects).requireOwner(USER_ID.toString(), "other-site");
        mvc.perform(post("/api/v1/versions/create").contentType(MediaType.APPLICATION_JSON)
                .content("{\"projectSlug\":\"other-site\",\"prompt\":\"hello\"}"))
                .andExpect(status().isNotFound());
        verify(service, never()).submit(anyString(), eq("other-site"), anyString(), any());
        mvc.perform(post("/api/v1/versions/create").contentType(MediaType.APPLICATION_JSON)
                .content("{\"projectSlug\":\"mysite\",\"prompt\":\" \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/versions/create").contentType(MediaType.APPLICATION_JSON)
                .content("{\"projectSlug\":\"mysite\",\"prompt\":\"hello\",\"fromVersion\":\"v1\"}"))
                .andExpect(status().isAccepted());
        mvc.perform(post("/api/v1/versions/create").contentType(MediaType.APPLICATION_JSON)
                .content("{\"projectSlug\":\"mysite\",\"prompt\":\"hello\",\"fromVersion\":\"../v1\"}"))
                .andExpect(status().isBadRequest());
        verify(projects, times(2)).requireOwner(USER_ID.toString(), "mysite");
        verify(service).submit("11111111-1111-4111-8111-111111111111", "mysite", "hello", null);
        verify(service).submit("11111111-1111-4111-8111-111111111111", "mysite", "hello", "v1");
    }
}
