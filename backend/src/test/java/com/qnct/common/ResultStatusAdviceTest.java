package com.qnct.common;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 审计第②项：Result.fail 的业务错误码必须在 HTTP 层可见，
 * 不能统一返回 200 让网关/监控漏统计。
 */
class ResultStatusAdviceTest {

    @RestController
    static class ProbeController {
        @GetMapping("/probe/ok")
        Result<Void> ok() {
            return Result.ok();
        }

        @GetMapping("/probe/bad")
        Result<Void> bad() {
            return Result.fail(400, "参数错误");
        }

        @GetMapping("/probe/conflict")
        Result<Void> conflict() {
            return Result.fail(409, "状态冲突");
        }
    }

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ProbeController())
            .setControllerAdvice(new ResultStatusAdvice())
            .build();

    @Test
    void successStaysHttp200() throws Exception {
        mvc.perform(get("/probe/ok"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
    }

    @Test
    void badRequestMapsToHttp400() throws Exception {
        mvc.perform(get("/probe/bad"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void conflictMapsToHttp409() throws Exception {
        mvc.perform(get("/probe/conflict"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409));
    }
}
