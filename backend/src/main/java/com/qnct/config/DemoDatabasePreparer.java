package com.qnct.config;

import com.qnct.QnctApplication;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class DemoDatabasePreparer implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    private static final Logger log = LoggerFactory.getLogger(DemoDatabasePreparer.class);
    private static final Pattern JDBC_URL = Pattern.compile("^jdbc:mysql://([^/]+)/([^?]+)(?:\\?.*)?$");
    private static final Pattern SAFE_USER = Pattern.compile("^[A-Za-z0-9_.-]+$");
    private static final Pattern SAFE_HOST = Pattern.compile("^[A-Za-z0-9_.%:-]+$");

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        Environment env = context.getEnvironment();
        if (!QnctApplication.isDemoRequested()) {
            throw new IllegalStateException("Demo profile must be activated with -demo");
        }
        String demoDatabase = env.getProperty("app.demo.database-name", "qnct_demo");
        String productionDatabase = env.getProperty("app.demo.production-database-name", "qnct");
        if (!"qnct_demo".equals(demoDatabase) || demoDatabase.equalsIgnoreCase(productionDatabase)) {
            throw new IllegalStateException("Unsafe demo database name: " + demoDatabase);
        }

        String jdbcUrl = env.getProperty("spring.datasource.url", "");
        Matcher matcher = JDBC_URL.matcher(jdbcUrl);
        if (!matcher.matches() || !demoDatabase.equals(matcher.group(2))) {
            throw new IllegalStateException("Demo datasource does not target " + demoDatabase);
        }
        String query = jdbcUrl.contains("?") ? jdbcUrl.substring(jdbcUrl.indexOf('?') + 1) : "";
        String serverUrl = "jdbc:mysql://" + matcher.group(1) + "/" + (query.isEmpty() ? "" : "?" + query);
        String appUsername = env.getProperty("spring.datasource.username", "");
        String appPassword = env.getProperty("spring.datasource.password", "");
        if (!SAFE_USER.matcher(appUsername).matches()) {
            throw new IllegalStateException("Unsafe MySQL application username");
        }

        try (Connection appConnection = DriverManager.getConnection(serverUrl, appUsername, appPassword)) {
            if (databaseExists(appConnection, demoDatabase)) {
                log.info("Demo database already exists: {}", demoDatabase);
                return;
            }
            String account = currentAccount(appConnection);
            int separator = account.lastIndexOf('@');
            if (separator <= 0 || separator == account.length() - 1) {
                throw new IllegalStateException("Unable to determine MySQL application account host");
            }
            String accountUser = account.substring(0, separator);
            String accountHost = account.substring(separator + 1);
            if (!SAFE_USER.matcher(accountUser).matches() || !SAFE_HOST.matcher(accountHost).matches()) {
                throw new IllegalStateException("Unsafe MySQL application account");
            }

            String adminUsername = env.getProperty("MYSQL_ADMIN_USER", "");
            String adminPassword = env.getProperty("MYSQL_ADMIN_PASSWORD", "");
            if (adminUsername.isBlank() || adminPassword.isBlank()
                    || !SAFE_USER.matcher(adminUsername).matches()) {
                throw new IllegalStateException("MYSQL_ADMIN_USER/MYSQL_ADMIN_PASSWORD are required to create the demo database");
            }
            try (Connection adminConnection = DriverManager.getConnection(serverUrl, adminUsername, adminPassword)) {
                try (Statement statement = adminConnection.createStatement()) {
                    statement.executeUpdate("CREATE DATABASE IF NOT EXISTS `" + demoDatabase + "` "
                            + "DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci");
                    statement.execute("GRANT SELECT, INSERT, UPDATE, DELETE ON `" + demoDatabase + "`.* TO "
                            + sqlLiteral(accountUser) + "@" + sqlLiteral(accountHost));
                }
                log.info("Created demo database {} and granted DML to {}", demoDatabase, account);
            }
        } catch (Exception e) {
            throw new IllegalStateException("Unable to prepare demo database " + demoDatabase
                    + "; verify MYSQL_ADMIN_USER/MYSQL_ADMIN_PASSWORD and that the application account already exists", e);
        }
    }

    private boolean databaseExists(Connection connection, String database) throws Exception {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(
                     "SELECT SCHEMA_NAME FROM information_schema.schemata WHERE SCHEMA_NAME = '" + database + "'")) {
            return result.next();
        }
    }

    private String currentAccount(Connection connection) throws Exception {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT CURRENT_USER()")) {
            if (!result.next()) {
                throw new IllegalStateException("CURRENT_USER() returned no row");
            }
            return result.getString(1);
        }
    }

    private String sqlLiteral(String value) {
        return "'" + value.replace("\\", "\\\\").replace("'", "''") + "'";
    }
}
