package com.qnct.config;

import com.qnct.common.RateLimitExceededException;
import com.qnct.security.LoginUser;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.Bucket4j;
import io.github.bucket4j.Refill;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * {@link RateLimit} 注解 AOP 实现。
 * <p>
 * 使用 bucket4j 单机内存令牌桶（{@link Bucket}），桶实例缓存在 JVM 本地 {@link ConcurrentHashMap}。
 * 生产如需多实例协同，可替换为 bucket4j-redis 的 {@code RedisBucket}（key 保持一致即可平滑切换）。
 */
@Slf4j
@Aspect
@Component
public class RateLimitAspect {

    /**
     * 本地桶缓存：key = 前缀 ":" 维度 key；value = bucket4j 本地令牌桶（线程安全）。
     * 使用 {@link ConcurrentHashMap#computeIfAbsent} 保证并发下同一 key 只创建一次桶。
     */
    private final ConcurrentMap<String, Bucket> buckets = new ConcurrentHashMap<>();

    /**
     * 拦截所有 Controller 方法上的 {@link RateLimit}，并 fallback 到类级注解。
     */
    @Around("execution(* com.qnct.controller..*.*(..)) && @annotation(com.qnct.config.RateLimit)")
    public Object aroundMethod(ProceedingJoinPoint pjp) throws Throwable {
        Method method = ((MethodSignature) pjp.getSignature()).getMethod();
        RateLimit ann = method.getAnnotation(RateLimit.class);
        return doRateLimit(pjp, ann);
    }

    /**
     * 若类级别标注 {@link RateLimit}，但方法未标注，则此处兜底生效。
     */
    @Around("execution(* com.qnct.controller..*.*(..)) && !@annotation(com.qnct.config.RateLimit)")
    public Object aroundClass(ProceedingJoinPoint pjp) throws Throwable {
        Class<?> target = pjp.getTarget().getClass();
        RateLimit ann = target.getAnnotation(RateLimit.class);
        if (ann == null) {
            return pjp.proceed();
        }
        return doRateLimit(pjp, ann);
    }

    // ---------------------------------------------------------------------
    // 核心限流流程
    // ---------------------------------------------------------------------

    private Object doRateLimit(ProceedingJoinPoint pjp, RateLimit ann) throws Throwable {
        HttpServletRequest request = currentRequest();
        String prefix = resolvePrefix(ann, request);
        String ip = resolveIp(request);
        Long userId = resolveUserIdSafe(); // 可能为 null

        switch (ann.type()) {
            case USER -> {
                if (userId == null) {
                    // 接口要求按用户限流，但当前未登录 → 退化为按 IP 限
                    doConsume(prefix + ":ip:" + ip, ann);
                } else {
                    doConsume(prefix + ":user:" + userId, ann);
                }
            }
            case IP_OR_USER -> {
                if (userId != null) {
                    doConsume(prefix + ":user:" + userId, ann);
                } else {
                    doConsume(prefix + ":ip:" + ip, ann);
                }
            }
            case IP -> doConsume(prefix + ":ip:" + ip, ann);
            default -> doConsume(prefix + ":ip:" + ip, ann);
        }

        return pjp.proceed();
    }

    /** 尝试消耗 1 个令牌；不足则抛 {@link RateLimitExceededException}。 */
    private void doConsume(String bucketKey, RateLimit ann) {
        Bucket bucket = buckets.computeIfAbsent(bucketKey, k -> buildBucket(ann));
        if (!bucket.tryConsume(1)) {
            long retryAfter = Math.max(1L, ann.seconds());
            log.warn("[RateLimit] 限流触发 bucketKey={} requests={}/{}s", bucketKey, ann.requests(), ann.seconds());
            throw new RateLimitExceededException(retryAfter);
        }
    }

    /** 按注解参数构建 bucket4j 本地桶（匀速填充，窗口内上限 requests 次）。 */
    private Bucket buildBucket(RateLimit ann) {
        long capacity = Math.max(1, ann.requests());
        long seconds = Math.max(1L, ann.seconds());
        Bandwidth bw = Bandwidth.classic(
                capacity,
                Refill.smooth(capacity, Duration.ofSeconds(seconds))
        );
        return Bucket4j.builder()
                .addLimit(bw)
                .build();
    }

    // ---------------------------------------------------------------------
    // 辅助解析
    // ---------------------------------------------------------------------

    private String resolvePrefix(RateLimit ann, HttpServletRequest request) {
        if (ann.key() != null && !ann.key().isBlank()) {
            return ann.key();
        }
        // 回落到请求 URI（去掉 query string）
        String uri = request.getRequestURI();
        return uri == null || uri.isBlank() ? "default" : uri;
    }

    /** 从代理转发头链中解析真实 IP，多值时取首个；最后回落到 {@code getRemoteAddr}。 */
    private String resolveIp(HttpServletRequest request) {
        String[] headers = {"X-Forwarded-For", "X-Real-IP", "X-Forwarded"};
        for (String h : headers) {
            String v = request.getHeader(h);
            if (v != null && !v.isBlank()) {
                String first = v.split(",")[0].trim();
                if (!first.isBlank()) {
                    return first;
                }
            }
        }
        String remote = request.getRemoteAddr();
        return remote == null ? "unknown" : remote;
    }

    /**
     * 安全地读取当前登录用户 ID；未登录 / 匿名 / 上下文为空 → 返回 null，不抛异常。
     * 供公开接口（登录、注册、验真等）在未登录场景下使用。
     */
    private Long resolveUserIdSafe() {
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth == null || !auth.isAuthenticated()) {
                return null;
            }
            Object principal = auth.getPrincipal();
            if (principal instanceof LoginUser u && u.getId() != null) {
                return u.getId();
            }
            return null;
        } catch (Exception ignored) {
            // SecurityContext 在某些异步 / Filter 提前执行场景下会抛 NPE；一律降级为未登录。
            return null;
        }
    }

    private HttpServletRequest currentRequest() {
        ServletRequestAttributes attrs =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs == null) {
            throw new IllegalStateException("当前线程未绑定 HttpServletRequest，无法执行限流");
        }
        return attrs.getRequest();
    }
}
