package com.rootdock.agent;

import com.rootdock.agent.common.exceptions.ValidationException;
import com.rootdock.agent.version.VersionService;

import com.rootdock.agent.project.ProjectService;
import com.rootdock.agent.project.ProjectDao;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ProjectServiceTest {
    @Test void initializesScreenshotForFirstVersion() {
        var projects = mock(ProjectDao.class);
        var versions = mock(VersionService.class);
        var screenshots = mock(com.rootdock.agent.version.VersionScreenshotService.class);
        var service = new ProjectService(projects, versions, mock(com.rootdock.agent.jobs.JobBuilderDao.class), screenshots);
        when(versions.initiate("my-site", "template")).thenReturn(new VersionService.InitializedProject("my-site", "template", "v1"));
        var result = service.initiate("owner", "my-site", "My site", "template");
        assertEquals("v1", result.version());
        var order = inOrder(versions, screenshots);
        order.verify(versions).initiate("my-site", "template");
        order.verify(versions).cleanupInitializedProjectOnRollback("my-site");
        order.verify(screenshots).capture("my-site", "v1");
    }

    @Test void onlyOwnerCanAccessProject() {
        var projects = mock(ProjectDao.class);
        var service = new ProjectService(projects, mock(VersionService.class), mock(com.rootdock.agent.jobs.JobBuilderDao.class), mock(com.rootdock.agent.version.VersionScreenshotService.class));
        when(projects.belongsToUser("owner", "my-site")).thenReturn(true);
        when(projects.belongsToUser("other", "my-site")).thenReturn(false);
        assertDoesNotThrow(() -> service.requireOwner("owner", "my-site"));
        var error = assertThrows(ValidationException.class, () -> service.requireOwner("other", "my-site"));
        assertEquals(HttpStatus.NOT_FOUND, error.getStatus());
    }
}
