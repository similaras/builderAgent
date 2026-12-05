package com.rootdock.agent.user;

import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserTokenOrderProcessor {
    private final UserTokenOrderRepository orders;
    private final UserTokenBalanceDao balances;
    private final TokenBalanceInitializer initializer;
    private final ProcessedTokenOrderRepository processed;

    public UserTokenOrderProcessor(UserTokenOrderRepository orders, UserTokenBalanceDao balances, TokenBalanceInitializer initializer,
                                   ProcessedTokenOrderRepository processed) {
        this.orders = orders;
        this.balances = balances;
        this.initializer = initializer;
        this.processed = processed;
    }

    @Transactional
    public void process(UUID id, String externalStatus) {
        var order = orders.findByIdForUpdate(id).orElse(null);
        if (order == null || !UserTokenOrderStatus.WAITING_PAYMENT.equals(order.getStatus())) return;
        if (processed.existsById(order.getOrderNumber())) {
            orders.delete(order);
            return;
        }
        if ("PAID".equalsIgnoreCase(externalStatus)) {
            if (order.getTokens() <= 0) throw new IllegalStateException("Order token amount must be positive");
            processed.saveAndFlush(new ProcessedTokenOrder(order.getOrderNumber()));
            if (balances.add(order.getUserId(), order.getTokens()) == 0) {
                try {
                    initializer.create(order.getUserId());
                } catch (DataIntegrityViolationException ex) {
                    if (balances.findByUserId(order.getUserId()).isEmpty()) throw ex;
                }
                if (balances.add(order.getUserId(), order.getTokens()) != 1)
                    throw new IllegalStateException("Token balance could not be updated");
            }
            orders.delete(order);
        } else if ("CANCELLED".equalsIgnoreCase(externalStatus) || "COMPLETED".equalsIgnoreCase(externalStatus)) {
            processed.saveAndFlush(new ProcessedTokenOrder(order.getOrderNumber()));
            orders.delete(order);
        }
    }
}
