package com.qnct.config;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 接口限流注解（Spring AOP + bucket4j 单机内存令牌桶实现）。
 * <p>
 * 支持加在 Controller 类或单个方法上；若两者同时标注，方法级覆盖类级。
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RateLimit {

    /** 时间窗口内允许的请求数（令牌桶容量 / 填充速率） */
    int requests() default 10;

    /** 时间窗口（秒）。窗口内以恒定速率填充 {@code requests} 个令牌 */
    long seconds() default 60;

    /**
     * 限流 key 前缀；为空时默认使用 Controller 方法的请求路径。
     * 最终桶 key = prefix + ":" + dimKey。
     */
    String key() default "";

    /** 限流维度：IP / 用户ID / 两者皆可（取已登录的 userId，否则回落到 IP） */
    RateLimitType type() default RateLimitType.IP;
}
