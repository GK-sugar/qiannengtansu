package com.qnct.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.mock.env.MockEnvironment;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DatabaseExistenceInitializerTest {

    private final MockEnvironment environment = new MockEnvironment()
            .withProperty("spring.datasource.url", "jdbc:mysql://127.0.0.1:3306/qnct?useSSL=false")
            .withProperty("spring.datasource.username", "qnct")
            .withProperty("spring.datasource.password", "secret");

    private final ConfigurableApplicationContext context = mock(ConfigurableApplicationContext.class);
    private final DatabaseExistenceInitializer initializer = new DatabaseExistenceInitializer();

    @BeforeEach
    void setUp() {
        when(context.getEnvironment()).thenReturn(environment);
    }

    @Test
    void acceptsExistingDatabase() throws Exception {
        Connection connection = mock(Connection.class);
        PreparedStatement statement = mock(PreparedStatement.class);
        ResultSet result = mock(ResultSet.class);
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        when(statement.executeQuery()).thenReturn(result);
        when(result.next()).thenReturn(true);

        try (MockedStatic<DriverManager> driverManager = mockStatic(DriverManager.class)) {
            driverManager.when(() -> DriverManager.getConnection(
                    "jdbc:mysql://127.0.0.1:3306/?useSSL=false", "qnct", "secret")).thenReturn(connection);

            assertDoesNotThrow(() -> initializer.initialize(context));
            verify(statement).setString(1, "qnct");
        }
    }

    @Test
    void rejectsMissingDatabase() throws Exception {
        Connection connection = mock(Connection.class);
        PreparedStatement statement = mock(PreparedStatement.class);
        ResultSet result = mock(ResultSet.class);
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        when(statement.executeQuery()).thenReturn(result);
        when(result.next()).thenReturn(false);

        try (MockedStatic<DriverManager> driverManager = mockStatic(DriverManager.class)) {
            driverManager.when(() -> DriverManager.getConnection(
                    "jdbc:mysql://127.0.0.1:3306/?useSSL=false", "qnct", "secret")).thenReturn(connection);

            IllegalStateException exception = assertThrows(IllegalStateException.class,
                    () -> initializer.initialize(context));
            assertTrue(exception.getMessage().contains("Required database 'qnct'"));
        }
    }

    @Test
    void wrapsDatabaseConnectionFailure() {
        SQLException failure = new SQLException("MySQL is unavailable");
        try (MockedStatic<DriverManager> driverManager = mockStatic(DriverManager.class)) {
            driverManager.when(() -> DriverManager.getConnection(
                    "jdbc:mysql://127.0.0.1:3306/?useSSL=false", "qnct", "secret")).thenThrow(failure);

            IllegalStateException exception = assertThrows(IllegalStateException.class,
                    () -> initializer.initialize(context));
            assertTrue(exception.getMessage().contains("Unable to verify required database 'qnct'"));
            assertSame(failure, exception.getCause());
        }
    }

    @Test
    void rejectsUnsupportedJdbcUrl() {
        environment.setProperty("spring.datasource.url", "jdbc:h2:mem:qnct");

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> initializer.initialize(context));
        assertTrue(exception.getMessage().contains("Unsupported spring.datasource.url"));
    }
}
