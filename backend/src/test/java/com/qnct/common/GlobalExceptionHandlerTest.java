package com.qnct.common;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 未知路由统一返回 404，而不是被兜底成 500。
 */
class GlobalExceptionHandlerTest {

    @Test
    void unknownRouteMapsTo404() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        Result<Void> result = handler.onNotFound(new RuntimeException("no handler"));
        assertEquals(404, result.getCode());
    }
}
