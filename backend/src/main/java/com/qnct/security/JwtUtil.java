package com.qnct.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import com.qnct.util.Sha256Util;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * JWT 工具：签发 / 校验（HS256），过期时间取配置 app.jwt.expire-minutes。
 * 登出吊销优先写 Redis（按 token 指纹 + 到期 TTL），多实例/重启后仍生效；
 * Redis 不可用时降级为本地内存黑名单。
 */
@Component
public class JwtUtil {

    private static final Logger log = LoggerFactory.getLogger(JwtUtil.class);
    private static final String REVOKE_KEY_PREFIX = "qnct:jwt:revoked:";

    @Value("${app.jwt.secret}")
    private String secret;

    @Value("${app.jwt.expire-minutes:120}")
    private long expireMinutes;

    @Autowired(required = false)
    private StringRedisTemplate redis;

    /** 本地黑名单：key 为 token 的 SHA-256 指纹，value 为原过期时间；Redis 不可用时兜底。 */
    private final Map<String, Long> revoked = new ConcurrentHashMap<>();
    private final AtomicLong lastFallbackWarn = new AtomicLong();

    private SecretKey key() {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public String issue(Long uid, String username, Map<String, Object> claims) {
        Date now = new Date();
        return Jwts.builder()
                .subject(username)
                .id(String.valueOf(uid))
                .claims(claims)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expireMinutes * 60_000L))
                .signWith(key())
                .compact();
    }

    public Claims parse(String token) {
        return Jwts.parser().verifyWith(key()).build()
                .parseSignedClaims(token).getPayload();
    }

    /** 登出时把 Token 加入黑名单，保留到原过期时间。 */
    public void revoke(String token) {
        if (token == null || token.isBlank()) return;
        try {
            Date expiration = parse(token).getExpiration();
            long exp = expiration == null ? 0 : expiration.getTime();
            long now = System.currentTimeMillis();
            if (exp <= now) return;
            String fingerprint = fingerprint(token);
            // 本地先落一份，Redis 抖动时当前实例仍能拒绝
            revoked.put(fingerprint, exp);
            revoked.entrySet().removeIf(e -> e.getValue() < now);
            if (redis != null) {
                try {
                    long ttlSeconds = Math.max(1L, (exp - now + 999L) / 1000L);
                    redis.opsForValue().set(REVOKE_KEY_PREFIX + fingerprint, "1",
                            ttlSeconds, TimeUnit.SECONDS);
                } catch (Exception e) {
                    warnFallback(e);
                }
            }
        } catch (Exception ignored) {
            // 非法/过期 Token 无需加入黑名单
        }
    }

    public boolean revoked(String token) {
        if (token == null || token.isBlank()) return false;
        String fingerprint = fingerprint(token);
        long now = System.currentTimeMillis();
        Long localExp = revoked.get(fingerprint);
        if (localExp != null) {
            if (localExp >= now) return true;
            revoked.remove(fingerprint);
        }
        if (redis != null) {
            try {
                if (Boolean.TRUE.equals(redis.hasKey(REVOKE_KEY_PREFIX + fingerprint))) {
                    return true;
                }
            } catch (Exception e) {
                warnFallback(e);
            }
        }
        return false;
    }

    public boolean valid(String token) {
        try {
            return !revoked(token) && parse(token).getExpiration().after(new Date());
        } catch (Exception e) {
            return false;
        }
    }

    private static String fingerprint(String token) {
        return Sha256Util.hex(token);
    }

    private void warnFallback(Exception e) {
        long now = System.currentTimeMillis();
        long last = lastFallbackWarn.get();
        if (now - last > 60_000L && lastFallbackWarn.compareAndSet(last, now)) {
            log.warn("JWT 吊销 Redis 不可用，降级本地黑名单：{}", e.toString());
        }
    }
}