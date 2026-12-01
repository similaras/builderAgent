package com.rootdock.agent.conf;

import com.rootdock.agent.version.RunnerProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootApplication(scanBasePackages = "com.rootdock.agent")
@EntityScan("com.rootdock.agent")
@EnableJpaRepositories("com.rootdock.agent")
@EnableConfigurationProperties(RunnerProperties.class)
@EnableScheduling
public class BuilderApplication {
    public static void main(String[] args) {
        SpringApplication.run(BuilderApplication.class, args);
    }
}
