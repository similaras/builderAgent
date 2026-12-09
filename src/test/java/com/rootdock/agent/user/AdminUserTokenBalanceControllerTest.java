package com.rootdock.agent.user;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AdminUserTokenBalanceControllerTest {
    @Test void returnsAllBalanceFieldsAndEmail() throws Exception {
        var service = mock(UserTokenBalanceService.class);
        var timestamp = Instant.parse("2026-01-01T10:00:00Z");
        when(service.findAllWithEmail()).thenReturn(List.of(new UserTokenBalanceService.AdminBalanceResponse(
                "user-1", 5000, timestamp, timestamp, "user@example.com")));
        var mvc = MockMvcBuilders.standaloneSetup(new AdminUserTokenBalanceController(service)).build();
        mvc.perform(get("/api/admin/v1/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].userId").value("user-1"))
                .andExpect(jsonPath("$[0].balance").value(5000))
                .andExpect(jsonPath("$[0].createdAt").exists())
                .andExpect(jsonPath("$[0].updatedAt").exists())
                .andExpect(jsonPath("$[0].authEmail").value("user@example.com"));
    }
}
