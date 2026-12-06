package com.qnct.migration;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ISSUE-09 回归：迁移日志与兼容性配置不能被改回噪声模式。
 */
class FlywaySettingsTest {

    @Test
    void migrationLogNoiseAndOrderingStayConfigured() throws Exception {
        String yml;
        try (var in = new ClassPathResource("application.yml").getInputStream()) {
            yml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        assertTrue(yml.contains("DefaultSqlScriptExecutor: error"),
                "V25 INSERT IGNORE 的重复键告警需要收敛到 error 级别");
        assertTrue(yml.contains("out-of-order: false"), "生产纪律：禁止乱序执行迁移");
        assertTrue(yml.contains("placeholder-replacement: false"),
                "迁移脚本不使用 Flyway 占位符，避免注释中的 ${...} 被替换");
        assertTrue(yml.contains("validate-on-migrate: true"), "启动时必须校验迁移 checksum");
    }
}
