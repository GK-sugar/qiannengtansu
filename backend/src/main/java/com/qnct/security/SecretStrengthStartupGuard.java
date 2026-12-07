package com.qnct.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 生产启动密钥强度守卫：JWT/HASH/MySQL/Redis 使用占位或弱口令时拒绝启动。
 * 独立于 DemoAccountStartupGuard，确保默认模板未改密钥不会带病上线。
 */
@Component
@Profile("prod")
public class SecretStrengthStartupGuard implements ApplicationRunner {

    private final String jwtSecret;
    private final String hashSalt;
    private final String dbPassword;
    private final String redisPassword;

    public SecretStrengthStartupGuard(
            @Value("${app.jwt.secret:}") String jwtSecret,
            @Value("${app.hash.salt:}") String hashSalt,
            @Value("${spring.datasource.password:}") String dbPassword,
            @Value("${spring.data.redis.password:}") String redisPassword) {
        this.jwtSecret = jwtSecret;
        this.hashSalt = hashSalt;
        this.dbPassword = dbPassword;
        this.redisPassword = redisPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<String> problems = new ArrayList<>();
        check(problems, "JWT_SECRET", jwtSecret, 32);
        check(problems, "HASH_SALT", hashSalt, 16);
        check(problems, "MYSQL_APP_PASSWORD", dbPassword, 12);
        check(problems, "REDIS_PASSWORD", redisPassword, 12);
        if (!problems.isEmpty()) {
            throw new IllegalStateException("生产密钥强度不足，拒绝启动：" + String.join("；", problems));
        }
    }

    private void check(List<String> problems, String name, String value, int minLength) {
        if (value == null || value.isBlank()) {
            problems.add(name + " 未配置");
            return;
        }
        String lower = value.toLowerCase(Locale.ROOT);
        boolean placeholder = lower.contains("change-this") || lower.contains("please-change")
                || lower.contains("your-domain") || "password".equals(lower);
        if (placeholder) {
            problems.add(name + " 仍是模板占位值");
        } else if (value.length() < minLength) {
            problems.add(name + " 长度需 ≥" + minLength + " 位");
        }
    }
}
