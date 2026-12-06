package com.qnct.common;

import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * 把 Result 的业务错误码（400~599）映射为真实 HTTP 状态码：
 * 控制器里的 return Result.fail(code, msg) 无需逐处改抛 BizException，
 * 网关、监控和访问日志也能按 HTTP 状态码统计错误。
 * 仅处理直接返回 Result 的接口；ResponseEntity 的显式状态不受影响。
 */
@ControllerAdvice
public class ResultStatusAdvice implements ResponseBodyAdvice<Result<?>> {

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return Result.class.isAssignableFrom(returnType.getParameterType());
    }

    @Override
    public Result<?> beforeBodyWrite(Result<?> body, MethodParameter returnType, MediaType selectedContentType,
                                     Class<? extends HttpMessageConverter<?>> selectedConverterType,
                                     ServerHttpRequest request, ServerHttpResponse response) {
        if (body != null && body.getCode() >= 400 && body.getCode() <= 599) {
            response.setStatusCode(HttpStatusCode.valueOf(body.getCode()));
        }
        return body;
    }
}
