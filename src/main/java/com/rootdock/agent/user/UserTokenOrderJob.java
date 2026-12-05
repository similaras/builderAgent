package com.rootdock.agent.user;

import jakarta.annotation.PreDestroy;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class UserTokenOrderJob {
    private static final Logger log = LoggerFactory.getLogger(UserTokenOrderJob.class);
    private final UserTokenOrderRepository orders;
    private final OrderStatusClient client;
    private final UserTokenOrderProcessor processor;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final AtomicBoolean running = new AtomicBoolean();

    public UserTokenOrderJob(UserTokenOrderRepository orders, OrderStatusClient client, UserTokenOrderProcessor processor) {
        this.orders = orders;
        this.client = client;
        this.processor = processor;
    }

    @Scheduled(fixedDelayString = "${orders.poll-interval:3s}")
    public void schedule() {
        if (!client.isConfigured() || !running.compareAndSet(false, true)) return;
        try {
            worker.execute(() -> {
                try { poll(); }
                finally { running.set(false); }
            });
        } catch (RuntimeException ex) {
            running.set(false);
            throw ex;
        }
    }

    void poll() {
        for (var order : orders.findAllByStatus(UserTokenOrderStatus.WAITING_PAYMENT)) {
            try {
                processor.process(order.getId(), client.getStatus(order.getOrderNumber()));
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception ex) {
                log.warn("Could not check token order {}: {}", order.getId(), ex.getMessage());
            }
        }
    }

    @PreDestroy
    void stop() { worker.shutdownNow(); }
}
