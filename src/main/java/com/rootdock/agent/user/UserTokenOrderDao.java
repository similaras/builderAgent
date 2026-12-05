package com.rootdock.agent.user;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Repository;

@Repository
public class UserTokenOrderDao {
    private final UserTokenOrderRepository orders;
    private final EntityManager entityManager;

    public UserTokenOrderDao(UserTokenOrderRepository orders, EntityManager entityManager) {
        this.orders = orders;
        this.entityManager = entityManager;
    }

    public boolean existsByOrderNumber(String orderNumber) { return orders.existsByOrderNumber(orderNumber); }

    public UserTokenOrder insert(String userId, String orderNumber, long tokens) {
        var order = new UserTokenOrder(userId, orderNumber, tokens, UserTokenOrderStatus.WAITING_PAYMENT);
        entityManager.persist(order);
        entityManager.flush();
        return order;
    }
}
