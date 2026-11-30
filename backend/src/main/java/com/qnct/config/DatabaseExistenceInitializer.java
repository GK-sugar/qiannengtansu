package com.qnct.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class DatabaseExistenceInitializer implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    private static final Logger log = LoggerFactory.getLogger(DatabaseExistenceInitializer.class);
    private static final Pattern MYSQL_URL = Pattern.compile("^jdbc:mysql://([^/]+)/([^?]+)(?:\\?.*)?$");

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        Environment environment = context.getEnvironment();
        String jdbcUrl = environment.getProperty("spring.datasource.url", "");
        String username = environment.getProperty("spring.datasource.username", "");
        String password = environment.getProperty("spring.datasource.password", "");

        Matcher matcher = MYSQL_URL.matcher(jdbcUrl);
        if (!matcher.matches()) {
            throw new IllegalStateException("Unsupported spring.datasource.url; expected jdbc:mysql://host:port/database");
        }

        String database = matcher.group(2);
        String query = jdbcUrl.contains("?") ? jdbcUrl.substring(jdbcUrl.indexOf('?') + 1) : "";
        String serverUrl = "jdbc:mysql://" + matcher.group(1) + "/" + (query.isEmpty() ? "" : "?" + query);

        try (Connection connection = DriverManager.getConnection(serverUrl, username, password);
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT SCHEMA_NAME FROM information_schema.schemata WHERE SCHEMA_NAME = ?")) {
            statement.setString(1, database);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new IllegalStateException("Required database '" + database
                            + "' does not exist or is not accessible to the configured user");
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Unable to verify required database '" + database
                    + "'; check spring.datasource.url, credentials, and MySQL availability", e);
        }

        log.info("Required database exists: {}", database);
    }
}
