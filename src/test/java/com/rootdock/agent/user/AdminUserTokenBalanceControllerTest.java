package com.rootdock.agent.user;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.http.MediaType;
import com.rootdock.agent.conf.ApiErrors;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AdminUserTokenBalanceControllerTest {
    @Test void updatesBalanceAndRejectsNegativeOrMissingValue() throws Exception {
        var service = mock(UserTokenBalanceService.class);
        when(service.updateBalance("user-1", 0)).thenReturn(new UserTokenBalanceService.BalanceResponse("user-1", 0, null, null));
        var mvc = MockMvcBuilders.standaloneSetup(new AdminUserTokenBalanceController(service)).setControllerAdvice(new ApiErrors()).build();
        mvc.perform(put("/api/admin/v1/balance/users/user-1").contentType(MediaType.APPLICATION_JSON).content("{\"balance\":0}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.balance").value(0));
        mvc.perform(put("/api/admin/v1/balance/users/user-1").contentType(MediaType.APPLICATION_JSON).content("{\"balance\":-1}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/admin/v1/balance/users/user-1").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        verify(service).updateBalance("user-1", 0);
        verifyNoMoreInteractions(service);
    }
    @Test void returnsAllBalanceFieldsAndEmail() throws Exception {
        var service = mock(UserTokenBalanceService.class);
        var timestamp = Instant.parse("2026-01-01T10:00:00Z");
        when(service.findAllWithEmail()).thenReturn(List.of(new UserTokenBalanceService.AdminBalanceResponse(
                "user-1", 5000, timestamp, timestamp, "user@example.com")));
        var mvc = MockMvcBuilders.standaloneSetup(new AdminUserTokenBalanceController(service)).build();
        mvc.perform(get("/api/admin/v1/balance/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].userId").value("user-1"))
                .andExpect(jsonPath("$[0].balance").value(5000))
                .andExpect(jsonPath("$[0].createdAt").exists())
                .andExpect(jsonPath("$[0].updatedAt").exists())
                .andExpect(jsonPath("$[0].authEmail").value("user@example.com"));
    }
}
