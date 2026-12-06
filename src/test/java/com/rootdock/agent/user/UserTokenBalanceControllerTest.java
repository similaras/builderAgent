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
    @Test void createsOrderForAuthenticatedUserAndValidatesRequest() throws Exception {
        var user = mock(UserRequestScope.class);
        var orders = mock(UserTokenOrderService.class);
        var userId = UUID.randomUUID();
        when(user.getUserId()).thenReturn(userId);
        var response = new UserTokenOrderService.OrderResponse(UUID.randomUUID(), userId.toString(), "ORD-123", 5000L, UserTokenOrderStatus.WAITING_PAYMENT, null, null);
        when(orders.create(userId.toString(), "ORD-123", 5000L)).thenReturn(response);
        var mvc = MockMvcBuilders.standaloneSetup(new UserTokenBalanceController(mock(UserTokenBalanceService.class), user, orders))
                .setControllerAdvice(new ApiErrors()).build();
        mvc.perform(post("/api/v1/users/token-balance/order/create").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderNumber\":\"ORD-123\",\"tokens\":5000}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.userId").value(userId.toString()))
                .andExpect(jsonPath("$.status").value("WAITING_PAYMENT"));
        mvc.perform(post("/api/v1/users/token-balance/order/create").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderNumber\":\" \",\"tokens\":0}"))
                .andExpect(status().isBadRequest());
        verify(orders).create(userId.toString(), "ORD-123", 5000L);
        verifyNoMoreInteractions(orders);
    }

    @Test void usesAuthenticatedUserAndValidatesAmount() throws Exception {
        var user = mock(UserRequestScope.class);
        var service = mock(UserTokenBalanceService.class);
        UUID owner = UUID.randomUUID();
        when(user.getUserId()).thenReturn(owner);
        when(service.create(owner.toString())).thenReturn(new UserTokenBalanceService.BalanceResponse(owner.toString(), 5000, null, null));
        var mvc = MockMvcBuilders.standaloneSetup(new UserTokenBalanceController(service, user, mock(UserTokenOrderService.class))).setControllerAdvice(new ApiErrors()).build();
        mvc.perform(post("/api/v1/users/token-balance")).andExpect(status().isCreated()).andExpect(jsonPath("$.balance").value(5000));
        mvc.perform(get("/api/v1/users/token-balance")).andExpect(status().isOk());
        mvc.perform(post("/api/v1/users/token-balance/deduct").contentType(MediaType.APPLICATION_JSON).content("{\"amount\":-1}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/users/token-balance/deduct").contentType(MediaType.APPLICATION_JSON).content("{\"amount\":20}"))
                .andExpect(status().isOk());
        verify(service).deduct(owner.toString(), 20);
        verify(service).get(owner.toString());
    }
}
