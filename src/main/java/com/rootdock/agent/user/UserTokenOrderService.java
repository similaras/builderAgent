package com.rootdock.agent.user;

import com.rootdock.agent.common.exceptions.ValidationException;
import java.time.Instant;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserTokenOrderService {
    private final UserTokenOrderDao orders;

    public UserTokenOrderService(UserTokenOrderDao orders) { this.orders = orders; }

    @Transactional
    public OrderResponse create(String userId, String orderNumber, long tokens) {
        if (orders.existsByOrderNumber(orderNumber)) throw duplicateOrder();
        try {
            var order = orders.insert(userId, orderNumber, tokens);
            return new OrderResponse(order.getId(), order.getUserId(), order.getOrderNumber(), order.getTokens(),
                    order.getStatus(), order.getCreatedAt(), order.getUpdatedAt());
        } catch (DataIntegrityViolationException ex) {
            for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
                if (cause instanceof org.hibernate.exception.ConstraintViolationException violation
                        && "uq_user_token_order_number".equalsIgnoreCase(violation.getConstraintName())) throw duplicateOrder();
            }
            throw ex;
        }
    }

    private static ValidationException duplicateOrder() {
        return new ValidationException("TOKEN_ORDER_ALREADY_EXISTS", "Token order already exists");
    }

    public record OrderResponse(UUID id, String userId, String orderNumber, long tokens, String status,
                                Instant createdAt, Instant updatedAt) {}
}
