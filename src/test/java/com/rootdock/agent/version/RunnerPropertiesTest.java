package com.rootdock.agent.version;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.assertEquals;

class RunnerPropertiesTest {
    @Test void resolvesRelativeDirectoryAgainstProcessWorkingDirectory() {
        var environment = new MockEnvironment()
                .withProperty("runner.project-directory", ".")
                .withProperty("runner.workspace-directory", "workspace");
        var properties = Binder.get(environment).bind("runner", RunnerProperties.class).get();
        assertEquals(Path.of(".").toAbsolutePath().normalize(), properties.projectPath());
        assertEquals(Path.of("workspace").toAbsolutePath().normalize(), properties.workspacePath());
    }
}
