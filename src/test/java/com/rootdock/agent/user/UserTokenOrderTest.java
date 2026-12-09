package com.rootdock.agent.user;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.*;
import com.rootdock.agent.common.exceptions.ValidationException;

@SpringBootTest(classes = UserTokenBalanceTest.TestConfig.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:orders_test;DB_CLOSE_DELAY=-1;INIT=CREATE SCHEMA IF NOT EXISTS core",
        "spring.datasource.username=sa", "spring.datasource.password=", "spring.datasource.hikari.schema=CORE",
        "spring.liquibase.user=sa", "spring.liquibase.password=", "spring.jpa.hibernate.ddl-auto=validate",
        "spring.liquibase.change-log=classpath:db/changelog/token-order-test.xml"
})
class UserTokenOrderTest {
    @Autowired UserTokenOrderRepository orders;
    @Autowired TransactionTemplate transactions;
    @Autowired UserTokenOrderService service;
    @Autowired UserTokenOrderProcessor processor;
    @Autowired UserTokenBalanceService balances;
    @Autowired UserAuthenticationService authentication;
    @Autowired BuilderUserRepository users;

    @Test void loginCreatesAndUpdatesUserAndRetainsLegacyUser() {
        assertEquals("legacy-user", users.findByUserId("legacy-user").orElseThrow().getUserId());
        assertNotNull(users.findByUserId("legacy-user").orElseThrow().getUpdatedAt());
        var first = authentication.login("login-user", "first@example.com");
        assertEquals("login-user", first.userId());
        assertEquals("first@example.com", first.authEmail());
        assertNotNull(first.createdAt());
        var firstUpdatedAt = users.findByUserId("login-user").orElseThrow().getUpdatedAt();
        assertNotNull(firstUpdatedAt);
        var second = authentication.login("login-user", "updated@example.com");
        assertEquals("updated@example.com", second.authEmail());
        assertEquals(first.createdAt(), second.createdAt());
        assertEquals("updated@example.com", users.findByUserId("login-user").orElseThrow().getAuthEmail());
        assertTrue(users.findByUserId("login-user").orElseThrow().getUpdatedAt().isAfter(firstUpdatedAt));
    }

    @Test void creditsPaidOrderOnceAndInitializesMissingBalance() {
        var order = service.create("paid-user", "order-paid-test", 2000);
        processor.process(order.id(), "WAITING_PAYMENT");
        assertTrue(orders.findById(order.id()).isPresent());
        processor.process(order.id(), "PAID");
        assertEquals(7000, balances.get("paid-user").balance());
        assertThrows(ValidationException.class, () -> service.create("other-user", "order-paid-test", 2000));
        assertTrue(orders.findById(order.id()).isEmpty());
        processor.process(order.id(), "PAID");
        assertEquals(7000, balances.get("paid-user").balance());
    }

    @Test void removesCancelledAndCompletedWithoutCrediting() {
        for (String status : java.util.List.of("CANCELLED", "COMPLETED")) {
            var order = service.create("cancel-user", "order-" + status, 1000);
            processor.process(order.id(), status);
            assertTrue(orders.findById(order.id()).isEmpty());
        }
        assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> balances.get("cancel-user"));
    }

    @Test void createsOrderAndRejectsDuplicateOrderNumber() {
        var result = service.create("user-2", "order-service-test", 2000);
        assertEquals("user-2", result.userId());
        assertEquals(UserTokenOrderStatus.WAITING_PAYMENT, result.status());
        assertNotNull(result.createdAt());
        var duplicate = assertThrows(ValidationException.class, () -> service.create("other-user", "order-service-test", 2000));
        assertEquals("TOKEN_ORDER_ALREADY_EXISTS", duplicate.getCode());
    }

    @Test void persistsOrderAndAuditsStatusUpdates() {
        var saved = transactions.execute(status -> orders.saveAndFlush(new UserTokenOrder("user-1", "order-1", 5000L, UserTokenOrderStatus.WAITING_PAYMENT)));
        assertNotNull(saved.getCreatedAt());
        assertNotNull(saved.getUpdatedAt());
        assertTrue(orders.findByOrderNumberAndUserId("order-1", "other-user").isEmpty());
        transactions.executeWithoutResult(status -> {
            var order = orders.findByOrderNumberAndUserId("order-1", "user-1").orElseThrow();
            order.setStatus(UserTokenOrderStatus.PAID);
            orders.saveAndFlush(order);
        });
        var updated = orders.findById(saved.getId()).orElseThrow();
        assertEquals(UserTokenOrderStatus.PAID, updated.getStatus());
        assertEquals(5000L, updated.getTokens());
        assertEquals(saved.getCreatedAt(), updated.getCreatedAt());
        assertFalse(updated.getUpdatedAt().isBefore(saved.getUpdatedAt()));
    }
}
