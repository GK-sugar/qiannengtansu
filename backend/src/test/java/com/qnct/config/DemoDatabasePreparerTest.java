package com.qnct.config;

import com.qnct.QnctApplication;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DemoDatabasePreparerTest {

    @AfterEach
    void clearFlag() {
        ReflectionTestUtils.setField(QnctApplication.class, "demoRequested", false);
        System.clearProperty("qnct.demo.requested");
    }

    @Test
    void rejectsDemoProfileWithoutFlag() {
        ReflectionTestUtils.setField(QnctApplication.class, "demoRequested", false);
        System.setProperty("qnct.demo.requested", "true");
        ConfigurableApplicationContext context = context(new MockEnvironment());
        assertThrows(IllegalStateException.class, () -> new DemoDatabasePreparer().initialize(context));
    }

    @Test
    void rejectsUnsafeDemoDatabaseName() {
        ReflectionTestUtils.setField(QnctApplication.class, "demoRequested", true);
        MockEnvironment env = new MockEnvironment()
                .withProperty("app.demo.database-name", "mysql")
                .withProperty("app.demo.production-database-name", "qnct")
                .withProperty("spring.datasource.url", "jdbc:mysql://127.0.0.1:3306/mysql");
        assertThrows(IllegalStateException.class, () -> new DemoDatabasePreparer().initialize(context(env)));
    }

    @Test
    void rejectsProductionDatabaseAsDemo() {
        ReflectionTestUtils.setField(QnctApplication.class, "demoRequested", true);
        MockEnvironment env = new MockEnvironment()
                .withProperty("app.demo.database-name", "qnct")
                .withProperty("app.demo.production-database-name", "qnct")
                .withProperty("spring.datasource.url", "jdbc:mysql://127.0.0.1:3306/qnct");
        assertThrows(IllegalStateException.class, () -> new DemoDatabasePreparer().initialize(context(env)));
    }

    private ConfigurableApplicationContext context(MockEnvironment env) {
        ConfigurableApplicationContext context = mock(ConfigurableApplicationContext.class);
        when(context.getEnvironment()).thenReturn(env);
        return context;
    }
}
