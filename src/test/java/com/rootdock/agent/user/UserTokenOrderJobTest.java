package com.rootdock.agent.user;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;

class UserTokenOrderJobTest {
    @Test void pollsWaitingOrdersAndContinuesAfterServiceFailure() throws Exception {
        var repository = mock(UserTokenOrderRepository.class);
        var client = mock(OrderStatusClient.class);
        var processor = mock(UserTokenOrderProcessor.class);
        var failed = new UserTokenOrder("user", "failed", 1000, UserTokenOrderStatus.WAITING_PAYMENT);
        var paid = new UserTokenOrder("user", "paid", 2000, UserTokenOrderStatus.WAITING_PAYMENT);
        when(repository.findAllByStatus(UserTokenOrderStatus.WAITING_PAYMENT)).thenReturn(List.of(failed, paid));
        when(client.getStatus("failed")).thenThrow(new IllegalStateException("HTTP 503"));
        when(client.getStatus("paid")).thenReturn("PAID");
        var job = new UserTokenOrderJob(repository, client, processor);
        try {
            job.poll();
            verify(processor).process(paid.getId(), "PAID");
            verifyNoMoreInteractions(processor);
        } finally { job.stop(); }
    }
}
