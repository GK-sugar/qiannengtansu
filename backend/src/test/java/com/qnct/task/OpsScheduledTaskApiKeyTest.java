package com.qnct.task;

import com.qnct.service.CreditScoreService;
import com.qnct.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OpsScheduledTaskApiKeyTest {

    @Mock
    private JdbcTemplate jdbc;
    @Mock
    private CreditScoreService creditScore;
    @Mock
    private NotificationService notifications;

    @Test
    void scheduledScanMarksExpiredApiKeys() {
        OpsScheduledTask task = new OpsScheduledTask(jdbc, creditScore, notifications);
        when(jdbc.update(contains("UPDATE sys_api_key SET status='EXPIRED'"))).thenReturn(2);

        task.expireApiKeys();

        verify(jdbc).update(contains("expire_time IS NOT NULL AND expire_time <= NOW()"));
    }
}
