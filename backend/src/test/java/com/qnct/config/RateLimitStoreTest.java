package com.qnct.config;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RateLimitStoreTest {

    @Test
    void localFallbackAllowsThenBlocksAndEvictsIdleBucket() {
        RateLimitStore store = new RateLimitStore(null);

        assertTrue(store.tryConsume("api:ip:127.0.0.1", 2, 60));
        assertTrue(store.tryConsume("api:ip:127.0.0.1", 2, 60));
        assertFalse(store.tryConsume("api:ip:127.0.0.1", 2, 60));
        assertEquals(1, store.localSize());

        store.cleanupLocal(System.currentTimeMillis() + 200_000L);
        assertEquals(0, store.localSize());
    }

    @Test
    @SuppressWarnings("unchecked")
    void redisCounterIsSharedAcrossInstances() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(RedisScript.class), anyList(), any()))
                .thenReturn(1L, 3L);

        RateLimitStore instanceA = new RateLimitStore(redis);
        RateLimitStore instanceB = new RateLimitStore(redis);

        assertTrue(instanceA.tryConsume("login:ip:10.0.0.1", 2, 60));
        assertFalse(instanceB.tryConsume("login:ip:10.0.0.1", 2, 60));

        ArgumentCaptor<RedisScript> script = ArgumentCaptor.forClass(RedisScript.class);
        verify(redis, times(2)).execute(script.capture(), anyList(), any());
        assertTrue(script.getValue().getScriptAsString().contains("EXPIRE"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void redisFailureFallsBackToLocalBucket() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(RedisScript.class), anyList(), any()))
                .thenThrow(new RedisConnectionFailureException("redis down"));

        RateLimitStore store = new RateLimitStore(redis);

        assertTrue(store.tryConsume("ai:user:1", 1, 60));
        assertFalse(store.tryConsume("ai:user:1", 1, 60));
    }
}
