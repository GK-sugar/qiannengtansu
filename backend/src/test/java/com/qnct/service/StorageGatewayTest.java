package com.qnct.service;

import com.qnct.QnctApplication;
import com.qnct.common.BizException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StorageGatewayTest {

    @TempDir
    Path tempDir;

    @AfterEach
    void clearDemoFlag() {
        ReflectionTestUtils.setField(QnctApplication.class, "demoRequested", false);
    }

    @Test
    void demoForcesOssToLocalStorage() {
        StorageGateway gateway = gateway("oss", tempDir.resolve("demo"), tempDir.resolve("prod"), true);

        gateway.init();

        assertEquals("local", ReflectionTestUtils.getField(gateway, "type"));
        assertTrue(Files.isDirectory(tempDir.resolve("demo")));
    }

    @Test
    void demoRejectsProductionNestedStorageDirectory() {
        StorageGateway gateway = gateway("local", tempDir.resolve("prod/demo"), tempDir.resolve("prod"), true);

        assertThrows(BizException.class, gateway::init);
    }

    @Test
    void unknownStorageTypeIsRejected() {
        StorageGateway gateway = gateway("unknown", tempDir.resolve("prod"), tempDir.resolve("prod"), false);

        assertThrows(BizException.class, gateway::init);
    }

    @Test
    void productionCanUseItsConfiguredLocalDirectory() {
        Path production = tempDir.resolve("prod");
        StorageGateway gateway = gateway("local", production, production, false);

        assertDoesNotThrow(gateway::init);
        assertTrue(Files.isDirectory(production));
    }

    private StorageGateway gateway(String type, Path localDir, Path productionDir, boolean demo) {
        MockEnvironment environment = new MockEnvironment();
        if (demo) {
            environment.setActiveProfiles("demo");
            ReflectionTestUtils.setField(QnctApplication.class, "demoRequested", true);
        }
        StorageGateway gateway = new StorageGateway(environment);
        ReflectionTestUtils.setField(gateway, "type", type);
        ReflectionTestUtils.setField(gateway, "localDir", localDir.toString());
        ReflectionTestUtils.setField(gateway, "productionLocalDir", productionDir.toString());
        return gateway;
    }
}
