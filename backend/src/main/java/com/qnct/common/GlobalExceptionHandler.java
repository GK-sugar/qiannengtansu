package com.qnct.common;

import com.qnct.alert.AlertLevel;
import com.qnct.alert.AlertService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 全局异常处理器：
 * - 业务异常按 code 映射到正确的 HTTP 状态码（避免前端把 {code:401} 当成功）；
 * - 5xx 兜底异常触发 P1_HIGH 告警，避免静默丢失；
 * - 告警通道关闭时自动降级为 ERROR 日志。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @Autowired(required = false)
    private AlertService alertService;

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

    /** 查询参数 / 路径参数类型不匹配（如 id=abc），属于客户端错误 */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> onTypeMismatch(MethodArgumentTypeMismatchException e) {
        return Result.fail(400, "参数类型错误：" + e.getName());
    }

    /** 必填查询参数缺失或为空，属于客户端错误 */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> onMissingParam(MissingServletRequestParameterException e) {
        return Result.fail(400, "缺少必填参数：" + e.getParameterName());
    }

    /** 请求体不是合法 JSON / 无法反序列化 */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> onUnreadable(HttpMessageNotReadableException e) {
        return Result.fail(400, "请求体格式错误，请检查 JSON 结构");
    }

    /** HTTP 方法不允许（如用 GET 调 POST 接口） */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    @ResponseStatus(HttpStatus.METHOD_NOT_ALLOWED)
    public Result<Void> onMethodNotSupported(HttpRequestMethodNotSupportedException e) {
        return Result.fail(405, "不支持 " + e.getMethod() + " 方法，请使用 " + e.getSupportedHttpMethods());
    }

    /** multipart 请求缺少文件或格式错误 */
    @ExceptionHandler({MissingServletRequestPartException.class, MultipartException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<Void> onMultipart(Exception e) {
        return Result.fail(400, "缺少上传文件或表单格式错误");
    }

    @ExceptionHandler(AccessDeniedException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public Result<Void> onDenied(AccessDeniedException e) {
        return Result.fail(403, "无权访问该资源");
    }

    /** 未知路由：返回 404，而不是被兜底成 500 */
    @ExceptionHandler({NoHandlerFoundException.class, NoResourceFoundException.class})
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public Result<Void> onNotFound(Exception e) {
        return Result.fail(404, "接口不存在");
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

    /**
     * 未捕获异常（5xx）：除 ERROR 日志外，额外发 P1_HIGH 告警。
     * 避免每次请求一个告警风暴 — 由 AlertService 做 60s 去重。
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Result<Void>> onError(Exception e) {
        log.error("未捕获异常", e);
        if (alertService != null) {
            alertService.send(AlertLevel.P1_HIGH, "SERVER_5XX",
                    "后端未捕获异常（5xx）",
                    e.getClass().getSimpleName() + ": " + e.getMessage());
        }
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
            case 405 -> HttpStatus.METHOD_NOT_ALLOWED;
            case 409 -> HttpStatus.CONFLICT;
            case 429 -> HttpStatus.TOO_MANY_REQUESTS;
            case 503 -> HttpStatus.SERVICE_UNAVAILABLE;
            default -> code >= 500 ? HttpStatus.INTERNAL_SERVER_ERROR : HttpStatus.BAD_REQUEST;
        };
    }
}
