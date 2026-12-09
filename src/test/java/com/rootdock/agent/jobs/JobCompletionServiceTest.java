package com.rootdock.agent.jobs;

import static org.junit.jupiter.api.Assertions.*;
import com.rootdock.agent.conf.JpaAuditConfiguration;
import com.rootdock.agent.user.UserTokenBalance;
import com.rootdock.agent.user.UserTokenBalanceDao;
import com.rootdock.agent.user.UserTokenBalanceRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestExecutionListeners;
import org.springframework.test.context.support.DependencyInjectionTestExecutionListener;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(classes = JobCompletionServiceTest.TestConfig.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:completion_test;DB_CLOSE_DELAY=-1;INIT=CREATE SCHEMA IF NOT EXISTS core",
        "spring.datasource.username=sa", "spring.datasource.password=", "spring.datasource.hikari.schema=CORE",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.liquibase.enabled=false", "tokens.job-cost=1200", "tokens.default-balance=6000"
})
@TestExecutionListeners(listeners = DependencyInjectionTestExecutionListener.class)
class JobCompletionServiceTest {
    @Configuration @EnableAutoConfiguration
    @EntityScan(basePackageClasses = {JobBuilderEntity.class, UserTokenBalance.class})
    @EnableJpaRepositories(basePackageClasses = {JobBuilderRepository.class, UserTokenBalanceRepository.class})
    @Import({JpaAuditConfiguration.class, JobBuilderDao.class, UserTokenBalanceDao.class, JobCompletionService.class})
    static class TestConfig {}
    @Autowired JobBuilderDao jobs;
    @Autowired UserTokenBalanceDao balances;
    @Autowired JobCompletionService completion;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate transactions;

    @Test void listsJobsFromAllUsersNewestFirst() {
        var first = jobs.insert("admin-job-user-1", "site-a", "first", null);
        var second = jobs.insert("admin-job-user-2", "site-b", "second", null);
        jdbc.update("UPDATE core.builder_jobs SET created_at=? WHERE id=?", java.sql.Timestamp.from(java.time.Instant.parse("2025-01-01T00:00:00Z")), first);
        jdbc.update("UPDATE core.builder_jobs SET created_at=? WHERE id=?", java.sql.Timestamp.from(java.time.Instant.parse("2025-01-02T00:00:00Z")), second);
        var actual = jobs.findAll().stream().filter(job -> job.getUserId().startsWith("admin-job-user-")).map(JobBuilderEntity::getId).toList();
        assertEquals(java.util.List.of(second, first), actual);
    }

    @Test void chargesOnceAndRollsBackWhenBalanceMissing() {
        transactions.executeWithoutResult(status -> balances.insert("owner"));
        var id = jobs.insert("owner", "site", "prompt", null);
        jdbc.update("UPDATE core.builder_jobs SET status='RUNNING' WHERE id=?", id);
        completion.complete(id, "owner", "v1", "workspace", "result", true);
        assertEquals(4800, balances.findByUserId("owner").orElseThrow().getBalance());
        assertEquals("DONE", jobs.findByIdAndUserId(id, "owner").orElseThrow().getStatus().name());
        assertThrows(IllegalStateException.class, () -> completion.complete(id, "owner", "v1", "workspace", "result", true));
        assertEquals(4800, balances.findByUserId("owner").orElseThrow().getBalance());
        var copy = jobs.insert("owner", "site", "", "v1");
        jdbc.update("UPDATE core.builder_jobs SET status='RUNNING' WHERE id=?", copy);
        completion.complete(copy, "owner", "v2", "workspace", "Restored from v1", false);
        assertEquals(4800, balances.findByUserId("owner").orElseThrow().getBalance());
        assertEquals("DONE", jobs.findByIdAndUserId(copy, "owner").orElseThrow().getStatus().name());
        assertEquals("Restored from v1", jobs.findByIdAndUserId(copy, "owner").orElseThrow().getResult());
        var missing = jobs.insert("missing", "site", "prompt", null);
        jdbc.update("UPDATE core.builder_jobs SET status='RUNNING' WHERE id=?", missing);
        assertThrows(IllegalStateException.class, () -> completion.complete(missing, "missing", "v1", "workspace", "result", true));
        assertEquals("RUNNING", jobs.findByIdAndUserId(missing, "missing").orElseThrow().getStatus().name());
    }
}
