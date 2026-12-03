package com.qnct.controller.enterprise;

import com.qnct.common.GlobalExceptionHandler;
import com.qnct.security.LoginUser;
import com.qnct.service.EvidenceChainService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 证据链查询接口：有效参数正常返回，非法参数（类型错误/缺参）必须是 400 而不是 500。
 */
class EvidenceControllerTest {

    private EvidenceChainService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(EvidenceChainService.class);
        mvc = MockMvcBuilders.standaloneSetup(new EvidenceController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        LoginUser user = new LoginUser(4L, "enterprise", "王总", "enterprise", 1001L,
                "贵州黔能矿业有限责任公司", "ROLE_ENTERPRISE", "ORG");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void validRequestReturnsOk() throws Exception {
        when(service.listByBiz("REPORT", 5320L, 1001L)).thenReturn(List.of());

        mvc.perform(get("/api/v1/enterprise/evidence/by-biz")
                        .param("type", "REPORT")
                        .param("id", "5320"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
    }

    @Test
    void nonNumericIdReturns400() throws Exception {
        mvc.perform(get("/api/v1/enterprise/evidence/by-biz")
                        .param("type", "REPORT")
                        .param("id", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void missingIdReturns400() throws Exception {
        mvc.perform(get("/api/v1/enterprise/evidence/by-biz")
                        .param("type", "REPORT"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }
}
