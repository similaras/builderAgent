package com.rootdock.agent;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class VersionControllerTest {
    @Test void returnsCreatedAndValidatesRequest() throws Exception {
        var service = mock(VersionService.class);
        when(service.create("user1", "hello")).thenReturn(
                new VersionService.Result("user1", "v001", "/workspace/user1/v001", "DONE"));
        var mvc = MockMvcBuilders.standaloneSetup(new VersionController(service))
                .setControllerAdvice(new ApiErrors()).build();
        mvc.perform(post("/api/versions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":\"user1\",\"prompt\":\"hello\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.version").value("v001"));
        mvc.perform(post("/api/versions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":\"../escape\",\"prompt\":\"hello\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/versions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":\"user1\",\"prompt\":\" \"}"))
                .andExpect(status().isBadRequest());
        verify(service, times(1)).create(anyString(), anyString());
    }
}
