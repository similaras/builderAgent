package com.rootdock.agent;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(RunnerProperties.class)
public class VersionApplication {
    public static void main(String[] args) {
        SpringApplication.run(VersionApplication.class, args);
    }
}
