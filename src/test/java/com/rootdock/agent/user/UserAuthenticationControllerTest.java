package com.rootdock.agent.user;

import com.rootdock.agent.conf.ApiErrors;
import com.rootdock.agent.security.UserRequestScope;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class UserAuthenticationControllerTest {
    @Test void usesContextUserAndValidatesEmail() throws Exception {
        var user = mock(UserRequestScope.class);
        var authentication = mock(UserAuthenticationService.class);
        var userId = UUID.randomUUID();
        when(user.getUserId()).thenReturn(userId);
        when(authentication.login(userId.toString(), "user@example.com"))
                .thenReturn(new UserAuthenticationService.UserResponse(userId.toString(), "user@example.com", null));
        var mvc = MockMvcBuilders.standaloneSetup(new UserAuthenticationController(authentication, user))
                .setControllerAdvice(new ApiErrors()).build();
        mvc.perform(post("/api/v1/users/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userEmail\":\"user@example.com\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.userId").value(userId.toString()))
                .andExpect(jsonPath("$.authEmail").value("user@example.com"));
        mvc.perform(post("/api/v1/users/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userEmail\":\"invalid-email\"}"))
                .andExpect(status().isBadRequest());
        verify(authentication).login(userId.toString(), "user@example.com");
        verifyNoMoreInteractions(authentication);
    }
}
