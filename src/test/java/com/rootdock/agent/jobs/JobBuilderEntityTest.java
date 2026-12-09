package com.rootdock.agent.jobs;

import static org.junit.jupiter.api.Assertions.*;
import com.rootdock.agent.conf.JpaAuditConfiguration;
import com.rootdock.agent.user.BuilderUser;
import jakarta.persistence.EntityManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.context.annotation.Import;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.context.TestExecutionListeners;
import org.springframework.test.context.support.DependencyInjectionTestExecutionListener;

@SpringBootTest(classes = JobBuilderEntityTest.TestConfig.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:audit_test;DB_CLOSE_DELAY=-1;INIT=CREATE SCHEMA IF NOT EXISTS core",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.hikari.schema=CORE",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.liquibase.enabled=false"
})
@TestExecutionListeners(listeners = DependencyInjectionTestExecutionListener.class)
class JobBuilderEntityTest {
    @Configuration
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = {JobBuilderEntity.class, BuilderUser.class})
    @EnableJpaRepositories(basePackageClasses = JobBuilderRepository.class)
    @Import(JpaAuditConfiguration.class)
    static class TestConfig {}

    @Autowired JobBuilderRepository repository;
    @Autowired EntityManager entityManager;
    @Autowired TransactionTemplate transactions;

    @Test void listsJobsWithEmailAndKeepsJobsWithoutUsers() {
        transactions.executeWithoutResult(status -> entityManager.persist(new BuilderUser("job-email-owner", "owner@example.com")));
        var first = repository.saveAndFlush(new JobBuilderEntity("job-email-owner", "site", "first", null));
        var second = repository.saveAndFlush(new JobBuilderEntity("missing-job-owner", "site", "second", null));
        var jobs = repository.findAllWithEmail();
        assertEquals("owner@example.com", jobs.stream().filter(j -> j.getJob().getId().equals(first.getId())).findFirst().orElseThrow().getAuthEmail());
        assertNull(jobs.stream().filter(j -> j.getJob().getId().equals(second.getId())).findFirst().orElseThrow().getAuthEmail());
    }

    @Test void historyFiltersUserAndProjectAndSortsNewestFirst() throws Exception {
        var first = repository.saveAndFlush(new JobBuilderEntity("history-user", "history-site", "first", null));
        Thread.sleep(10);
        var second = repository.saveAndFlush(new JobBuilderEntity("history-user", "history-site", "second", null));
        repository.saveAndFlush(new JobBuilderEntity("other-user", "history-site", "other", null));
        repository.saveAndFlush(new JobBuilderEntity("history-user", "other-site", "other project", null));
        assertEquals(java.util.List.of(second.getId(), first.getId()), repository
                .findByProjectSlugAndUserIdOrderByCreatedAtDescIdDesc("history-site", "history-user")
                .stream().map(JobBuilderEntity::getId).toList());
        assertTrue(repository.findByProjectSlugAndUserIdOrderByCreatedAtDescIdDesc("missing", "history-user").isEmpty());
    }

    @Test void generatesUuidAndAuditsCreationAndUpdates() throws Exception {
        var job = new JobBuilderEntity("user1", "mysite", "hello", null);
        assertNull(job.getId());
        job = repository.saveAndFlush(job);
        assertNotNull(job.getId());
        assertNotNull(job.getCreatedAt());
        assertNotNull(job.getUpdatedAt());
        var created = job.getCreatedAt();
        var updated = job.getUpdatedAt();
        Thread.sleep(10);
        ReflectionTestUtils.setField(job, "prompt", "updated");
        job = repository.saveAndFlush(job);
        assertEquals(created, job.getCreatedAt());
        assertTrue(job.getUpdatedAt().isAfter(updated));
        var stored = repository.findById(job.getId()).orElseThrow();
        assertEquals("updated", stored.getPrompt());
        assertNotNull(stored.getUpdatedAt());
        assertTrue(repository.findByIdAndUserId(job.getId(), "user1").isPresent());
        assertTrue(repository.findByIdAndUserId(job.getId(), "other").isEmpty());
    }
}
