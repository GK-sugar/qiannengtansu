package com.qnct.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JwtUtilTest {

    private static final String SECRET = "qnct-test-secret-key-0123456789abcdef";

    private final JwtUtil jwt = new JwtUtil();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(jwt, "secret", SECRET);
        ReflectionTestUtils.setField(jwt, "expireMinutes", 120L);
    }

    @Test
    void revokedTokenBecomesInvalid() {
        String token = jwt.issue(1L, "user", Map.of("roleKey", "enterprise"));
        assertTrue(jwt.valid(token));
        jwt.revoke(token);
        assertFalse(jwt.valid(token));
        assertTrue(jwt.revoked(token));
    }

    @Test
    void malformedTokenIsInvalid() {
        assertFalse(jwt.valid("not-a-jwt"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void revocationIsSharedAcrossInstancesAndSurvivesRestart() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        Set<String> revokedKeys = ConcurrentHashMap.newKeySet();
        doAnswer(invocation -> {
            revokedKeys.add(invocation.getArgument(0));
            return null;
        }).when(ops).set(anyString(), anyString(), anyLong(), any(TimeUnit.class));
        when(redis.hasKey(anyString())).thenAnswer(invocation -> revokedKeys.contains(invocation.getArgument(0)));

        JwtUtil instanceA = newJwt(redis);
        JwtUtil instanceB = newJwt(redis);
        String token = instanceA.issue(2L, "user2", Map.of("roleKey", "enterprise"));

        assertTrue(instanceA.valid(token));
        assertFalse(instanceB.revoked(token));

        instanceA.revoke(token);

        assertFalse(instanceB.valid(token));
        assertTrue(instanceB.revoked(token));
        assertTrue(newJwt(redis).revoked(token), "新实例（模拟重启）也应从 Redis 读到吊销状态");

        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Long> ttl = ArgumentCaptor.forClass(Long.class);
        verify(ops).set(key.capture(), eq("1"), ttl.capture(), eq(TimeUnit.SECONDS));
        assertTrue(key.getValue().startsWith("qnct:jwt:revoked:"));
        assertFalse(key.getValue().contains(token), "Redis key 不能保存明文 token");
        assertTrue(ttl.getValue() > 0);
        assertEquals(64, key.getValue().substring("qnct:jwt:revoked:".length()).length());
    }

    @Test
    @SuppressWarnings("unchecked")
    void redisFailureStillRevokesInCurrentInstance() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.opsForValue()).thenThrow(new RuntimeException("redis down"));
        JwtUtil instance = newJwt(redis);
        String token = instance.issue(3L, "user3", Map.of("roleKey", "enterprise"));

        instance.revoke(token);

        assertTrue(instance.revoked(token));
        assertFalse(instance.valid(token));
    }

    private JwtUtil newJwt(StringRedisTemplate redis) {
        JwtUtil created = new JwtUtil();
        ReflectionTestUtils.setField(created, "secret", SECRET);
        ReflectionTestUtils.setField(created, "expireMinutes", 120L);
        ReflectionTestUtils.setField(created, "redis", redis);
        return created;
    }
}
