package com.qnct.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 全局异常处理器：
 * - 业务异常按 code 映射到正确的 HTTP 状态码（避免前端把 {code:401} 当成功）；
 * - 兜底异常只记录日志、返回通用提示，不向客户端泄露 Java 异常原文。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BizException.class)
    public ResponseEntity<Result<Void>> onBiz(BizException e) {
        return ResponseEntity.status(mapStatus(e.getCode())).body(Result.fail(e.getCode(), e.getMessage()));
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, BindException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> onValid(BindException e) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(f -> f.getField() + " " + f.getDefaultMessage())
                .orElse("参数校验失败");
        return Result.fail(400, msg);
    }

    @ExceptionHandler(AccessDeniedException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public Result<Void> onDenied(AccessDeniedException e) {
        return Result.fail(403, "无权访问该资源");
    }

    /**
     * 应用层限流命中：返回 HTTP 429 + Retry-After 响应头 + JSON 体。
     * JSON 字段顺序与其他 Result 保持一致，并额外携带 retryAfter 秒数。
     */
    @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<Map<String, Object>> onRateLimit(RateLimitExceededException e) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", 429);
        body.put("msg", "请求过于频繁，请稍后重试");
        body.put("retryAfter", e.getRetryAfter());
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header("Retry-After", String.valueOf(e.getRetryAfter()))
                .body(body);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Result<Void>> onError(Exception e) {
        log.error("未捕获异常", e);
        // 不把 e.getMessage()（可能含 SQL/类名/NPE 原文）返回给客户端
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Result.fail(500, "服务异常，请稍后重试"));
    }

    /** 业务 code → HTTP 状态码映射 */
    private HttpStatus mapStatus(int code) {
        return switch (code) {
            case 401 -> HttpStatus.UNAUTHORIZED;
            case 403 -> HttpStatus.FORBIDDEN;
            case 404 -> HttpStatus.NOT_FOUND;
            default -> code >= 500 ? HttpStatus.INTERNAL_SERVER_ERROR : HttpStatus.BAD_REQUEST;
        };
    }
}
