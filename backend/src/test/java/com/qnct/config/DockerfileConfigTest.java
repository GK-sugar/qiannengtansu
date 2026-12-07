package com.qnct.config;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ISSUE-57 回归：后端镜像不得再执行 go-offline，并使用 BuildKit Maven 缓存。
 */
class DockerfileConfigTest {

    @Test
    void dockerfileUsesDependencyCacheWithoutGoOffline() throws Exception {
        String dockerfile = Files.readString(Path.of("Dockerfile"));

        assertFalse(dockerfile.contains("dependency:go-offline"));
        assertTrue(dockerfile.contains("--mount=type=cache,target=/root/.m2/repository"));
        assertTrue(dockerfile.contains("-s /workspace/maven-settings.xml"));
        assertTrue(dockerfile.contains("-DskipTests package"));
    }
}
