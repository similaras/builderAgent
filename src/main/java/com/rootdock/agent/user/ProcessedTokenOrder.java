package com.rootdock.agent.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "processed_token_order", schema = "core")
public class ProcessedTokenOrder {
    @Id
    @Column(name = "order_number", nullable = false, length = 128, updatable = false)
    private String orderNumber;

    @Column(name = "processed_at", nullable = false, updatable = false)
    private Instant processedAt;

    protected ProcessedTokenOrder() {}
    public ProcessedTokenOrder(String orderNumber) {
        this.orderNumber = orderNumber;
        this.processedAt = Instant.now();
    }
}
