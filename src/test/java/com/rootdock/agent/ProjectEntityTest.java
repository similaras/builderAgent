package com.rootdock.agent;

import com.rootdock.agent.project.ProjectEntity;
import com.rootdock.agent.conf.JpaAuditConfiguration;
import org.springframework.test.util.ReflectionTestUtils;
import com.rootdock.agent.project.ProjectRepository;
import com.rootdock.agent.project.ProjectDao;
import com.rootdock.agent.user.BuilderUser;
import jakarta.persistence.EntityManager;

import static org.junit.jupiter.api.Assertions.*;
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
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(classes = ProjectEntityTest.TestConfig.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:project_test;DB_CLOSE_DELAY=-1;INIT=CREATE SCHEMA IF NOT EXISTS core",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.datasource.hikari.schema=CORE",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.liquibase.enabled=false"
})
@TestExecutionListeners(listeners = DependencyInjectionTestExecutionListener.class)
class ProjectEntityTest {
    @Configuration
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = {ProjectEntity.class, BuilderUser.class})
    @EnableJpaRepositories(basePackageClasses = ProjectRepository.class)
    @Import({ProjectDao.class, JpaAuditConfiguration.class})
    static class TestConfig {}

    @Autowired ProjectDao dao;
    @Autowired ProjectRepository repository;
    @Autowired TransactionTemplate transactions;
    @Autowired EntityManager entityManager;

    @Test void listsProjectsWithEmailIncludingUsersWithoutAccounts() {
        transactions.executeWithoutResult(status -> {
            entityManager.persist(new BuilderUser("email-owner", "owner@example.com"));
            dao.insert("email-owner", "email-site", "With email");
            dao.insert("missing-owner", "missing-email-site", "Without email");
        });
        var projects = dao.findAllWithEmail();
        assertEquals("owner@example.com", projects.stream().filter(p -> p.getProjectSlug().equals("email-site")).findFirst().orElseThrow().getAuthEmail());
        assertNull(projects.stream().filter(p -> p.getProjectSlug().equals("missing-email-site")).findFirst().orElseThrow().getAuthEmail());
    }

    @Test void listsProjectsAcrossUsers() {
        transactions.executeWithoutResult(status -> {
            dao.insert("admin-list-owner-1", "admin-list-site-1", "First");
            dao.insert("admin-list-owner-2", "admin-list-site-2", "Second");
        });
        var projects = dao.findAll().stream().filter(project -> project.getProjectSlug().startsWith("admin-list-site-")).toList();
        assertEquals(2, projects.size());
        assertEquals(java.util.Set.of("admin-list-owner-1", "admin-list-owner-2"),
                projects.stream().map(ProjectEntity::getUserId).collect(java.util.stream.Collectors.toSet()));
    }

    @Test void auditsCreationAndUpdate() throws InterruptedException {
        transactions.executeWithoutResult(status -> dao.insert("audit-owner", "audit-site", "Original"));
        var created = repository.findById("audit-site").orElseThrow();
        assertNotNull(created.getCreatedAt());
        assertNotNull(created.getUpdatedAt());
        Thread.sleep(10);
        transactions.executeWithoutResult(status -> {
            var project = repository.findById("audit-site").orElseThrow();
            ReflectionTestUtils.setField(project, "projectName", "Updated");
            repository.saveAndFlush(project);
        });
        var updated = repository.findById("audit-site").orElseThrow();
        assertEquals(created.getCreatedAt(), updated.getCreatedAt());
        assertTrue(updated.getUpdatedAt().isAfter(created.getUpdatedAt()));
    }

    @Test void listsOnlyProjectsOwnedByUserNewestFirst() throws InterruptedException {
        transactions.executeWithoutResult(status -> {
            dao.insert("list-owner", "list-a", "A");
            dao.insert("other-owner", "list-other", "Other");
        });
        Thread.sleep(10);
        transactions.executeWithoutResult(status -> dao.insert("list-owner", "list-z", "Z"));
        assertEquals(java.util.List.of("list-z", "list-a"), dao.findByUserId("list-owner").stream()
                .map(ProjectEntity::getProjectSlug).toList());
        assertTrue(dao.findByUserId("nobody").isEmpty());
    }

    @Test void persistsOwnershipAndRejectsDuplicateSlugs() {
        transactions.executeWithoutResult(status -> dao.insert("owner", "my-site", "Mano svetainė"));
        assertEquals("owner", repository.findById("my-site").orElseThrow().getUserId());
        assertEquals("Mano svetainė", repository.findById("my-site").orElseThrow().getProjectName());
        assertTrue(dao.belongsToUser("owner", "my-site"));
        assertFalse(dao.belongsToUser("other", "my-site"));
        assertThrows(RuntimeException.class, () -> transactions.executeWithoutResult(status -> dao.insert("other", "my-site", "Kitas")));
        assertTrue(dao.belongsToUser("owner", "my-site"));
    }
}
