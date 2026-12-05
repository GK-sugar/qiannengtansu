package com.qnct.common;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 未知路由统一返回 404，而不是被兜底成 500；状态冲突必须返回 409。
 * 另覆盖客户端错误与业务码到 HTTP 状态的映射（ISSUE-05）。
 */
class GlobalExceptionHandlerTest {

    @Test
    void unknownRouteMapsTo404() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        Result<Void> result = handler.onNotFound(new RuntimeException("no handler"));
        assertEquals(404, result.getCode());
    }

    @Test
    void stateConflictMapsTo409() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        ResponseEntity<Result<Void>> response = handler.onBiz(new BizException(409, "状态已变化"));
        assertEquals(409, response.getStatusCode().value());
        assertEquals(409, response.getBody().getCode());
        assertEquals("状态已变化", response.getBody().getMsg());
    }

    @Test
    void mapsServiceUnavailable() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        ResponseEntity<Result<Void>> resp = handler.onBiz(new BizException(503, "视觉模型未配置"));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, resp.getStatusCode());
        assertEquals(503, resp.getBody().getCode());
    }

    @Test
    void mapsTooManyRequests() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        ResponseEntity<Result<Void>> resp = handler.onBiz(new BizException(429, "请求过于频繁"));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, resp.getStatusCode());
    }

    @Test
    void mapsMethodNotAllowed() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        Result<Void> resp = handler.onMethodNotSupported(
                new org.springframework.web.HttpRequestMethodNotSupportedException("GET"));
        assertEquals(405, resp.getCode());
    }
}
