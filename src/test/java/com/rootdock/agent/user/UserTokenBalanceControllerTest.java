package com.rootdock.agent.user;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.rootdock.agent.conf.ApiErrors;
import com.rootdock.agent.security.UserRequestScope;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class UserTokenBalanceControllerTest {
    @Test void usesAuthenticatedUserAndValidatesAmount() throws Exception {
        var user = mock(UserRequestScope.class);
        var service = mock(UserTokenBalanceService.class);
        UUID owner = UUID.randomUUID();
        when(user.getUserId()).thenReturn(owner);
        when(service.create(owner.toString())).thenReturn(new UserTokenBalanceService.BalanceResponse(owner.toString(), 5000, null, null));
        var mvc = MockMvcBuilders.standaloneSetup(new UserTokenBalanceController(service, user)).setControllerAdvice(new ApiErrors()).build();
        mvc.perform(post("/api/users/token-balance")).andExpect(status().isCreated()).andExpect(jsonPath("$.balance").value(5000));
        mvc.perform(get("/api/users/token-balance")).andExpect(status().isOk());
        mvc.perform(post("/api/users/token-balance/deduct").contentType(MediaType.APPLICATION_JSON).content("{\"amount\":-1}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/users/token-balance/deduct").contentType(MediaType.APPLICATION_JSON).content("{\"amount\":20}"))
                .andExpect(status().isOk());
        verify(service).deduct(owner.toString(), 20);
        verify(service).get(owner.toString());
    }
}
