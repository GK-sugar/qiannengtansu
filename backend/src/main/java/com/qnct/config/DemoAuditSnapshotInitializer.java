package com.qnct.config;

import com.qnct.QnctApplication;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;

/**
 * Demo 专用：确保审计快照表存在，并回填演示用字段级快照。
 * 生产环境不执行；生产由 Flyway V12 建表，真实操作由 AuditLogFilter 写入。
 */
@Slf4j
@Component
@Profile("demo")
@Order(10)
public class DemoAuditSnapshotInitializer implements ApplicationRunner {

    private final DataSource dataSource;

    public DemoAuditSnapshotInitializer(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!QnctApplication.isDemoRequested()) {
            throw new IllegalStateException("Demo profile must be activated with -demo");
        }
        try (Connection connection = dataSource.getConnection()) {
            execute(connection, "db/migration/V17__audit_snapshot.sql");
            execute(connection, "db/demo-audit-snapshots.sql");
            log.info("Demo audit snapshots initialized");
        } catch (Exception e) {
            throw new IllegalStateException("Demo audit snapshot initialization failed", e);
        }
    }

    private void execute(Connection connection, String resource) throws Exception {
        ScriptUtils.executeSqlScript(connection,
                new EncodedResource(new ClassPathResource(resource), StandardCharsets.UTF_8));
    }
}
