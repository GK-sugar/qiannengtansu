package com.qnct.config;

import com.qnct.QnctApplication;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DemoDatabaseInitializerTest {

    private final DataSource dataSource = mock(DataSource.class);
    private final Connection connection = mock(Connection.class);
    private final Statement statement = mock(Statement.class);
    private final ResultSet tableCount = mock(ResultSet.class);
    private final ResultSet versions = mock(ResultSet.class);
    private final DemoDatabaseInitializer initializer = new DemoDatabaseInitializer(dataSource);

    @BeforeEach
    void setUp() throws Exception {
        ReflectionTestUtils.setField(QnctApplication.class, "demoRequested", true);
        ReflectionTestUtils.setField(initializer, "demoDatabase", "qnct_demo");
        ReflectionTestUtils.setField(initializer, "jdbcUrl", "jdbc:mysql://127.0.0.1:3306/qnct_demo");
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getCatalog()).thenReturn("qnct_demo");
        when(connection.createStatement()).thenReturn(statement);
        when(tableCount.next()).thenReturn(true);
        when(tableCount.getInt(1)).thenReturn(1);
        when(statement.executeQuery(contains("information_schema.tables"))).thenReturn(tableCount);
        when(statement.executeQuery(contains("qnct_schema_version"))).thenReturn(versions);
    }

    @AfterEach
    void clearFlag() {
        ReflectionTestUtils.setField(QnctApplication.class, "demoRequested", false);
        System.clearProperty("qnct.demo.requested");
    }

    @Test
    void skipsInitializationWhenAllVersionsMatch() throws Exception {
        when(versions.next()).thenReturn(true);
        when(versions.getString(1)).thenReturn("1");
        when(versions.getString(2)).thenReturn("1");
        when(versions.getString(3)).thenReturn("1");

        assertDoesNotThrow(() -> initializer.run(null));
    }

    @Test
    void rejectsMismatchedVersion() throws Exception {
        when(versions.next()).thenReturn(true);
        when(versions.getString(1)).thenReturn("0");
        when(versions.getString(2)).thenReturn("1");
        when(versions.getString(3)).thenReturn("1");

        assertThrows(IllegalStateException.class, () -> initializer.run(null));
    }

    @Test
    void systemPropertyCannotBypassTrustedDemoFlag() {
        ReflectionTestUtils.setField(QnctApplication.class, "demoRequested", false);
        System.setProperty("qnct.demo.requested", "true");

        assertThrows(IllegalStateException.class, () -> initializer.run(null));
    }

    @Test
    void emptyDatabaseRequiresExplicitAdminCredentials() throws Exception {
        when(tableCount.getInt(1)).thenReturn(0);

        assertThrows(IllegalStateException.class, () -> initializer.run(null));
    }
}
