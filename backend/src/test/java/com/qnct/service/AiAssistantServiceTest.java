package com.qnct.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qnct.security.LoginUser;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AiAssistantServiceTest {

    private final LlmGateway llm = mock(LlmGateway.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final AiAssistantService service = new AiAssistantService(llm, jdbc, new ObjectMapper(), new AiContextService(jdbc));
    private final LoginUser enterprise = new LoginUser(1L, "enterprise", "王总", "enterprise", 1001L,
            "贵州黔能矿业有限责任公司", "ROLE_ENTERPRISE", "ORG");

    @Test
    void fallbackCapabilitiesOnlyListRolePages() {
        when(llm.live()).thenReturn(false);
        AiAssistantService.Reply reply = service.answer(enterprise, "你能做什么？", List.of(),
                "/enterprise/dashboard", "zh");
        assertFalse(reply.live());
        assertTrue(reply.text().contains("我是小碳"));
        assertTrue(reply.text().contains("数据看板"));
        assertFalse(reply.text().contains("态势感知大屏"));
        assertTrue(reply.nav().isEmpty());
    }

    @Test
    void fallbackNavigationMatchesAllowedPage() {
        AiAssistantService.Reply reply = service.answer(enterprise, "打开碳排核算与报告", List.of(),
                "/enterprise/dashboard", "zh");
        assertEquals(1, reply.nav().size());
        assertEquals("/enterprise/calc-report", reply.nav().get(0).path());
        assertEquals("Calculation & Report", reply.nav().get(0).titleEn());
    }

    @Test
    void navigationCannotReachOtherRolePage() {
        AiAssistantService.Reply reply = service.answer(enterprise, "打开注册审批", List.of(),
                "/enterprise/dashboard", "zh");
        assertTrue(reply.nav().isEmpty());
    }

    @Test
    void twoDigitFormulaCodesAreNotMatchedAsF1() {
        AiAssistantService.Reply f10 = service.answer(enterprise, "F10 哈希链公式是什么？", List.of(),
                "/enterprise/dashboard", "zh");
        assertTrue(f10.text().contains("F10 哈希链防篡改"));
        assertTrue(f10.text().startsWith("F10"));

        AiAssistantService.Reply f13 = service.answer(enterprise, "F13 关税影响怎么算？", List.of(),
                "/enterprise/dashboard", "zh");
        assertTrue(f13.text().contains("F13 CBAM 关税影响"));
    }

    @Test
    void englishFallbackHasNoChineseResidue() {
        when(llm.live()).thenReturn(false);
        AiAssistantService.Reply help = service.answer(enterprise, "what can you do?", List.of(),
                "/enterprise/dashboard", "en");
        assertTrue(help.text().contains("I'm Xiaotan"));
        assertFalse(help.text().matches("(?s).*[\\u4e00-\\u9fa5].*"),
                "英文模式降级回答不能出现中文正文");

        AiAssistantService.Reply data = service.answer(enterprise, "latest emission data", List.of(),
                "/enterprise/dashboard", "en");
        assertTrue(data.text().contains("[Live data]"));
        assertFalse(data.text().matches("(?s).*[\\u4e00-\\u9fa5].*"),
                "英文模式数据库实况标签必须为英文");
    }
}
