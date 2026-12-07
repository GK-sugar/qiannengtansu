package com.qnct.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.qnct.entity.SysApiKey;
import com.qnct.mapper.SysApiKeyMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OpenApiKeyServiceImplExpiryTest {

    @Mock
    private SysApiKeyMapper mapper;
    @Mock
    private JdbcTemplate jdbc;

    private OpenApiKeyServiceImpl service;

    @BeforeEach
    void setUp() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, SysApiKey.class);
        service = new OpenApiKeyServiceImpl(mapper, jdbc);
    }

    @Test
    void expiredKeyIsRejectedAndMarkedExpired() {
        SysApiKey key = new SysApiKey();
        key.setId(7L);
        key.setStatus("ACTIVE");
        key.setExpireTime(LocalDateTime.now().minusDays(1));
        when(mapper.selectOne(any())).thenReturn(key);
        when(jdbc.update(contains("status='EXPIRED'"), eq(7L))).thenReturn(1);

        assertNull(service.resolve("raw-key"));
        verify(jdbc).update(contains("status='EXPIRED'"), eq(7L));
    }

    @Test
    void activeUnexpiredKeyIsReturned() {
        SysApiKey key = new SysApiKey();
        key.setId(8L);
        key.setStatus("ACTIVE");
        key.setExpireTime(LocalDateTime.now().plusDays(30));
        when(mapper.selectOne(any())).thenReturn(key);

        assertEquals(8L, service.resolve("raw-key").getId());
    }

    @Test
    void createDefaultsScopeAndExpiry() {
        when(mapper.insert(any(SysApiKey.class))).thenReturn(1);

        Map<String, Object> result = service.create("k1", 1001L, "enterprise",
                null, 600, null, null, 4L);

        ArgumentCaptor<SysApiKey> captor = ArgumentCaptor.forClass(SysApiKey.class);
        verify(mapper).insert(captor.capture());
        SysApiKey row = captor.getValue();
        assertTrue(row.getScope().contains("open:passport"));
        assertNotNull(row.getExpireTime());
        assertTrue(row.getExpireTime().isAfter(LocalDateTime.now().plusDays(364)));
        assertNotNull(result.get("apiKey"));
        assertEquals(row.getExpireTime(), result.get("expireTime"));
    }

    @Test
    void createUsesProvidedExpiry() {
        when(mapper.insert(any(SysApiKey.class))).thenReturn(1);
        LocalDateTime expiry = LocalDateTime.now().plusDays(10);

        service.create("k2", 1001L, "enterprise", "open:read", 600, null, expiry, 4L);

        ArgumentCaptor<SysApiKey> captor = ArgumentCaptor.forClass(SysApiKey.class);
        verify(mapper).insert(captor.capture());
        assertEquals(expiry, captor.getValue().getExpireTime());
    }
}
