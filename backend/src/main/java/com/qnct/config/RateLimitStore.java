package com.qnct.config;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.Bucket4j;
import io.github.bucket4j.Refill;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 限流计数器存储：
 * - 配置了 StringRedisTemplate（prod 启用 Redis）时使用共享计数，多实例生效；
 *   Lua 脚本保证首次 INCR 同时设置 TTL，key 自动过期；
 * - Redis 不可用时降级为本地 bucket4j，并做空闲桶淘汰，避免内存持续增长。
 */
@Component
public class RateLimitStore {

    private static final Logger log = LoggerFactory.getLogger(RateLimitStore.class);

    private static final String KEY_PREFIX = "qnct:rate:";

    private static final DefaultRedisScript<Long> COUNTER_SCRIPT = new DefaultRedisScript<>(
            "local c = redis.call('INCR', KEYS[1]); "
                    + "if c == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]) end; "
                    + "return c",
            Long.class);

    private static final long IDLE_MIN_MS = 60_000L;
    private static final int LOCAL_MAX_SIZE = 10_000;

    private final StringRedisTemplate redis;
    private final ConcurrentMap<String, LocalBucket> localBuckets = new ConcurrentHashMap<>();
    private final AtomicLong localCalls = new AtomicLong();
    private final AtomicLong lastFallbackWarn = new AtomicLong();

    public RateLimitStore(@Autowired(required = false) StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** 尝试消耗一次配额；true=放行，false=触发限流。 */
    public boolean tryConsume(String bucketKey, int requests, long seconds) {
        int capacity = Math.max(1, requests);
        long windowSeconds = Math.max(1L, seconds);
        if (redis != null) {
            try {
                Long count = redis.execute(COUNTER_SCRIPT,
                        List.of(KEY_PREFIX + bucketKey), String.valueOf(windowSeconds));
                if (count != null) {
                    return count <= capacity;
                }
            } catch (Exception e) {
                warnFallback(e);
            }
        }
        return consumeLocal(bucketKey, capacity, windowSeconds);
    }

    private boolean consumeLocal(String bucketKey, int capacity, long windowSeconds) {
        long now = System.currentTimeMillis();
        long windowMs = windowSeconds * 1000L;
        LocalBucket local = localBuckets.compute(bucketKey, (key, old) -> {
            if (old == null) {
                return new LocalBucket(newBucket(capacity, windowSeconds), windowMs, now);
            }
            old.lastUsed = now;
            return old;
        });
        if (localBuckets.size() > LOCAL_MAX_SIZE || localCalls.incrementAndGet() % 1024 == 0) {
            cleanupLocal(now);
        }
        return local.bucket.tryConsume(1);
    }

    private static Bucket newBucket(int capacity, long seconds) {
        Bandwidth limit = Bandwidth.classic(capacity, Refill.smooth(capacity, Duration.ofSeconds(seconds)));
        return Bucket4j.builder().addLimit(limit).build();
    }

    /** 移除长时间未使用的本地桶；被淘汰的桶下次会以满额令牌重新创建。 */
    void cleanupLocal(long now) {
        localBuckets.entrySet().removeIf(entry -> {
            LocalBucket bucket = entry.getValue();
            long idleLimit = Math.max(IDLE_MIN_MS, bucket.windowMs * 2);
            return now - bucket.lastUsed > idleLimit;
        });
    }

    int localSize() {
        return localBuckets.size();
    }

    private void warnFallback(Exception e) {
        long now = System.currentTimeMillis();
        long last = lastFallbackWarn.get();
        if (now - last > 60_000L && lastFallbackWarn.compareAndSet(last, now)) {
            log.warn("限流 Redis 不可用，已降级为本地桶：{}", e.toString());
        }
    }

    private static final class LocalBucket {
        private final Bucket bucket;
        private final long windowMs;
        private volatile long lastUsed;

        private LocalBucket(Bucket bucket, long windowMs, long lastUsed) {
            this.bucket = bucket;
            this.windowMs = windowMs;
            this.lastUsed = lastUsed;
        }
    }
}
