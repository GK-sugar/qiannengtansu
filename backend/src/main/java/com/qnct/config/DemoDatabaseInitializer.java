package com.qnct.config;

import com.qnct.QnctApplication;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

@Component
@Profile("demo")
@Order(0)
public class DemoDatabaseInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDatabaseInitializer.class);
    private static final String SCHEMA_VERSION = "1";
    private static final String BASE_DATA_VERSION = "1";
    private static final String DEMO_SEED_VERSION = "1";

    private final DataSource dataSource;

    @Value("${app.demo.database-name:qnct_demo}")
    private String demoDatabase;

    @Value("${spring.datasource.url}")
    private String jdbcUrl;

    @Value("${MYSQL_ADMIN_USER:}")
    private String adminUsername;

    @Value("${MYSQL_ADMIN_PASSWORD:}")
    private String adminPassword;

    public DemoDatabaseInitializer(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!QnctApplication.isDemoRequested()) {
            throw new IllegalStateException("Demo profile must be activated with -demo");
        }
        try {
            try (Connection connection = dataSource.getConnection()) {
                verifyCatalog(connection);
                if (tableCount(connection) > 0) {
                    verifyVersions(connection);
                    log.info("Demo database already initialized; skipping seed");
                    return;
                }
            }
            initializeWithAdmin();
            verifyApplicationConnection();
        } catch (Exception e) {
            throw new IllegalStateException("Demo database initialization failed", e);
        }
    }

    private void initializeWithAdmin() throws Exception {
        if (adminUsername.isBlank() || adminPassword.isBlank()) {
            throw new IllegalStateException("MYSQL_ADMIN_USER/MYSQL_ADMIN_PASSWORD are required to initialize an empty demo database");
        }
        try (Connection connection = DriverManager.getConnection(jdbcUrl, adminUsername, adminPassword)) {
            verifyCatalog(connection);
            if (tableCount(connection) != 0) {
                verifyVersions(connection);
                return;
            }
            log.info("Initializing empty demo database {}", demoDatabase);
            execute(connection, "db/schema.sql");
            execute(connection, "db/base-data.sql");
            execute(connection, "db/demo-seed.sql");
            writeVersions(connection);
            log.info("Demo seed completed");
        }
    }

    private void verifyApplicationConnection() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            verifyCatalog(connection);
            verifyVersions(connection);
        }
    }

    private void verifyCatalog(Connection connection) throws Exception {
        String catalog = connection.getCatalog();
        if (!demoDatabase.equals(catalog)) {
            throw new IllegalStateException("Demo connection targets " + catalog + ", expected " + demoDatabase);
        }
    }

    private int tableCount(Connection connection) throws Exception {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(
                     "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE()")) {
            result.next();
            return result.getInt(1);
        }
    }

    private void execute(Connection connection, String resource) throws Exception {
        ScriptUtils.executeSqlScript(connection,
                new EncodedResource(new ClassPathResource(resource), StandardCharsets.UTF_8));
    }

    private void verifyVersions(Connection connection) throws Exception {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(
                     "SELECT schema_version, base_data_version, demo_seed_version FROM qnct_schema_version WHERE id = 1")) {
            if (!result.next()
                    || !SCHEMA_VERSION.equals(result.getString(1))
                    || !BASE_DATA_VERSION.equals(result.getString(2))
                    || !DEMO_SEED_VERSION.equals(result.getString(3))) {
                throw new IllegalStateException("Demo database schema/base/demo versions do not match");
            }
        }
    }

    private void writeVersions(Connection connection) throws Exception {
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO qnct_schema_version "
                    + "(id, schema_version, base_data_version, demo_seed_version, initialized_at) "
                    + "VALUES (1, '" + SCHEMA_VERSION + "', '" + BASE_DATA_VERSION + "', '"
                    + DEMO_SEED_VERSION + "', NOW())");
        }
    }
}
