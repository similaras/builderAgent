package com.rootdock.agent;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableConfigurationProperties(RunnerProperties.class)
@EnableScheduling
public class VersionApplication {
    public static void main(String[] args) {
        SpringApplication.run(VersionApplication.class, args);
    }
}
