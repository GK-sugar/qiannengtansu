package com.qnct.config;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ISSUE-46 回归：备份恢复跨平台、密码不进命令行、恢复前校验 SHA256、JDK 不再硬编码。
 */
class DeployScriptsTest {

    @Test
    void backupAndRestoreUseOptionFileAndChecksum() throws Exception {
        String backup = Files.readString(Path.of("../deploy/backup.sh"));
        String restore = Files.readString(Path.of("../deploy/restore.sh"));

        assertTrue(backup.contains("--defaults-extra-file"));
        assertTrue(restore.contains("--defaults-extra-file"));
        assertTrue(restore.contains("sha256sum -c"));
        assertTrue(restore.contains("backup.sh"));
        assertFalse(backup.contains("--password="));
        assertFalse(restore.contains("--password="));
    }

    @Test
    void powershellScriptsDoNotLeakPasswordOrHardcodeJdk() throws Exception {
        String backupPs = Files.readString(Path.of("../deploy/backup.ps1"));
        String restorePs = Files.readString(Path.of("../deploy/restore.ps1"));
        String startPs = Files.readString(Path.of("../scripts/start-backend.ps1"));
        String buildPs = Files.readString(Path.of("../scripts/build-backend.ps1"));

        assertTrue(backupPs.contains("--defaults-extra-file"));
        assertTrue(restorePs.contains("--defaults-extra-file"));
        assertTrue(restorePs.contains("SHA256"));
        assertFalse(backupPs.contains("--password="));
        assertFalse(restorePs.contains("--password="));
        assertFalse(startPs.contains("D:\\jdk"));
        assertFalse(buildPs.contains("D:\\jdk"));
    }

    @Test
    void shellScriptsUseLfLineEndingsAndAreDeclaredInGitAttributes() throws Exception {
        for (String script : List.of("../deploy/backup.sh", "../deploy/restore.sh",
                "../scripts/build-backend.sh", "../scripts/start-backend.sh")) {
            String text = Files.readString(Path.of(script), StandardCharsets.UTF_8);
            assertFalse(text.contains("\r"), script + " must use LF line endings for WSL/Linux");
        }
        String attributes = Files.readString(Path.of("../.gitattributes"), StandardCharsets.UTF_8);
        assertTrue(attributes.contains("*.sh text eol=lf"));
    }

    @Test
    void linuxBuildAndStartScriptsExist() throws Exception {
        String build = Files.readString(Path.of("../scripts/build-backend.sh"));
        String start = Files.readString(Path.of("../scripts/start-backend.sh"));

        assertTrue(build.contains("JAVA_HOME"));
        assertTrue(build.contains("mvn"));
        assertTrue(start.contains("JAVA_HOME"));
        assertTrue(start.contains("qnct-backend.jar"));
    }
}
