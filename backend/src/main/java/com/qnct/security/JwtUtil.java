package com.qnct.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * JWT 工具：签发 / 校验（HS256），过期时间取配置 app.jwt.expire-minutes
 */
@Component
public class JwtUtil {

    @Value("${app.jwt.secret}")
    private String secret;

    @Value("${app.jwt.expire-minutes:120}")
    private long expireMinutes;

    /** 登出黑名单：单实例内存实现；多实例部署需替换为 Redis/共享存储 */
    private final Map<String, Long> revoked = new ConcurrentHashMap<>();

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

    /** 登出时把 Token 加入黑名单，保留到原过期时间 */
    public void revoke(String token) {
        if (token == null || token.isBlank()) return;
        try {
            Date expiration = parse(token).getExpiration();
            long exp = expiration == null ? 0 : expiration.getTime();
            long now = System.currentTimeMillis();
            if (exp > now) revoked.put(token, exp);
            revoked.entrySet().removeIf(e -> e.getValue() < now);
        } catch (Exception ignored) {
            // 非法/过期 Token 无需加入黑名单
        }
    }

    public boolean revoked(String token) {
        Long exp = revoked.get(token);
        if (exp == null) return false;
        if (exp < System.currentTimeMillis()) {
            revoked.remove(token);
            return false;
        }
        return true;
    }

    public boolean valid(String token) {
        try {
            return !revoked(token) && parse(token).getExpiration().after(new Date());
        } catch (Exception e) {
            return false;
        }
    }
}