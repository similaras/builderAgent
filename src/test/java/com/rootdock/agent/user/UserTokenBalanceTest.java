package com.rootdock.agent.user;

import static org.junit.jupiter.api.Assertions.*;
import com.rootdock.agent.common.exceptions.ValidationException;
import com.rootdock.agent.conf.JpaAuditConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.TestExecutionListeners;
import org.springframework.test.context.support.DependencyInjectionTestExecutionListener;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest(classes = UserTokenBalanceTest.TestConfig.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:balance_test;DB_CLOSE_DELAY=-1;INIT=CREATE SCHEMA IF NOT EXISTS core",
        "spring.datasource.username=sa", "spring.datasource.password=", "spring.datasource.hikari.schema=CORE",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.liquibase.enabled=false", "tokens.default-balance=7000"
})
@TestExecutionListeners(listeners = DependencyInjectionTestExecutionListener.class)
class UserTokenBalanceTest {
    @Configuration @EnableAutoConfiguration
    @EntityScan(basePackageClasses = UserTokenBalance.class)
    @EnableJpaRepositories(basePackageClasses = UserTokenBalanceRepository.class)
    @Import({JpaAuditConfiguration.class, UserTokenBalanceDao.class, UserTokenBalanceService.class, TokenBalanceInitializer.class,
            UserTokenOrderDao.class, UserTokenOrderService.class, UserTokenOrderProcessor.class,
            BuilderUserDao.class, UserAuthenticationService.class})
    static class TestConfig {}
    @Autowired UserTokenBalanceService service;
    @Autowired UserAuthenticationService authentication;

    @Test void updatesExistingBalanceAndRejectsInvalidOrMissingUser() {
        service.create("admin-update-user");
        assertEquals(1234, service.updateBalance("admin-update-user", 1234).balance());
        assertEquals(0, service.updateBalance("admin-update-user", 0).balance());
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> service.updateBalance("admin-update-user", -1)).getStatusCode().value());
        assertEquals(404, assertThrows(ResponseStatusException.class, () -> service.updateBalance("nonexistent-admin-update", 1)).getStatusCode().value());
    }

    @Test void adminListsBalancesWithEmailIncludingUsersWithoutProfile() {
        authentication.login("admin-balance-user", "balance@example.com");
        service.create("admin-balance-user");
        service.create("admin-balance-no-profile");
        var balances = service.findAllWithEmail();
        var withEmail = balances.stream().filter(item -> item.userId().equals("admin-balance-user")).findFirst().orElseThrow();
        assertEquals("balance@example.com", withEmail.authEmail());
        assertEquals(7000, withEmail.balance());
        assertNotNull(withEmail.createdAt());
        assertNotNull(withEmail.updatedAt());
        var withoutProfile = balances.stream().filter(item -> item.userId().equals("admin-balance-no-profile")).findFirst().orElseThrow();
        assertNull(withoutProfile.authEmail());
    }

    @Test void initializesMissingBalanceAndRejectsEmptyBalance() {
        service.requirePositiveBalance("auto-owner");
        assertEquals(7000, service.get("auto-owner").balance());
        service.deduct("auto-owner", 7000);
        assertEquals("TOKEN_EXCEEDED", assertThrows(ValidationException.class, () -> service.requirePositiveBalance("auto-owner")).getCode());
        assertEquals(0, service.get("auto-owner").balance());
    }

    @Test void createsAndDeductsWithoutOverdraftOrReset() {
        var created = service.create("owner");
        assertEquals(7000, created.balance());
        assertNotNull(created.createdAt());
        assertNotNull(created.updatedAt());
        assertEquals(6800, service.deduct("owner", 200).balance());
        assertEquals(409, assertThrows(ResponseStatusException.class, () -> service.create("owner")).getStatusCode().value());
        assertEquals(409, assertThrows(ResponseStatusException.class, () -> service.deduct("owner", 6801)).getStatusCode().value());
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> service.deduct("owner", 0)).getStatusCode().value());
        assertEquals(404, assertThrows(ResponseStatusException.class, () -> service.deduct("missing", 1)).getStatusCode().value());
        assertEquals(6800, service.get("owner").balance());
    }
}
