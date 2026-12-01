package com.qnct.common;

/**
 * 应用层限流异常：由 {@link com.qnct.config.RateLimitAspect} 在令牌耗尽时抛出。
 * 携带建议的重试秒数（retryAfter），供 HTTP 429 + Retry-After 头 / JSON 使用。
 */
public class RateLimitExceededException extends RuntimeException {

    /** 建议客户端等待多少秒后再重试 */
    private final long retryAfter;

    public RateLimitExceededException(String message, long retryAfter) {
        super(message);
        this.retryAfter = retryAfter;
    }

    public RateLimitExceededException(long retryAfter) {
        super("请求过于频繁，请 " + retryAfter + " 秒后重试");
        this.retryAfter = retryAfter;
    }

    public long getRetryAfter() {
        return retryAfter;
    }
}
