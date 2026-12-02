package com.qnct.controller.enterprise;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.qnct.dto.ChatRequest;
import com.qnct.entity.EmissionFactor;
import com.qnct.entity.EntActivityData;
import com.qnct.entity.GovAnomalyAlert;
import com.qnct.mapper.EmissionFactorMapper;
import com.qnct.mapper.EntActivityDataMapper;
import com.qnct.mapper.GovAnomalyAlertMapper;
import com.qnct.security.LoginUser;
import com.qnct.service.LlmGateway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AI 上下文数据范围回归测试：所有实况查询必须限定当前企业，
 * 客户端传入的 context 不得进入提示词。
 */
class AiControllerIsolationTest {

    private final LlmGateway llm = mock(LlmGateway.class);
    private final EntActivityDataMapper activityMapper = mock(EntActivityDataMapper.class);
    private final EmissionFactorMapper factorMapper = mock(EmissionFactorMapper.class);
    private final GovAnomalyAlertMapper alertMapper = mock(GovAnomalyAlertMapper.class);
    private final org.springframework.jdbc.core.JdbcTemplate jdbc = mock(org.springframework.jdbc.core.JdbcTemplate.class);
    private final AiController controller = new AiController(llm, activityMapper, factorMapper, alertMapper, jdbc);

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void chatContextQueriesAreScopedToCurrentOrg() {
        authenticate(1001L);
        when(activityMapper.selectList(any())).thenReturn(List.of());
        when(factorMapper.selectList(any())).thenReturn(List.of());
        when(alertMapper.selectCount(any())).thenReturn(0L);
        when(llm.chat(anyString(), any(), anyString())).thenReturn("ok");

        controller.chat(new ChatRequest("问题", List.of(), null));

        ArgumentCaptor<QueryWrapper<EntActivityData>> activityCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(activityMapper).selectList(activityCaptor.capture());
        assertScopedToOrg(activityCaptor.getValue(), "org_id", 1001L);

        ArgumentCaptor<QueryWrapper<EmissionFactor>> factorCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(factorMapper).selectList(factorCaptor.capture());
        QueryWrapper<EmissionFactor> factorQuery = factorCaptor.getValue();
        assertTrue(factorQuery.getSqlSegment().contains("owner_org_id"), factorQuery.getSqlSegment());
        assertTrue(factorQuery.getParamNameValuePairs().containsValue(1001L), factorQuery.getSqlSegment());

        ArgumentCaptor<QueryWrapper<GovAnomalyAlert>> alertCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(alertMapper).selectCount(alertCaptor.capture());
        assertScopedToOrg(alertCaptor.getValue(), "org_id", 1001L);
    }

    @Test
    void clientSuppliedContextIsNotMergedIntoPrompt() {
        authenticate(1001L);
        when(activityMapper.selectList(any())).thenReturn(List.of());
        when(factorMapper.selectList(any())).thenReturn(List.of());
        when(alertMapper.selectCount(any())).thenReturn(0L);
        when(llm.chat(anyString(), any(), anyString())).thenReturn("ok");

        controller.chat(new ChatRequest("问题", List.of(), "【别家企业机密】排放 99999 t"));

        ArgumentCaptor<String> contextCaptor = ArgumentCaptor.forClass(String.class);
        verify(llm).chat(eq("问题"), any(), contextCaptor.capture());
        assertFalse(contextCaptor.getValue().contains("别家企业机密"));
        assertFalse(contextCaptor.getValue().contains("99999"));
    }

    private void assertScopedToOrg(QueryWrapper<?> query, String column, Long orgId) {
        assertTrue(query.getSqlSegment().contains(column), query.getSqlSegment());
        assertTrue(query.getParamNameValuePairs().containsValue(orgId), query.getSqlSegment());
    }

    private void authenticate(Long orgId) {
        LoginUser user = new LoginUser(4L, "enterprise", "王总", "enterprise", orgId,
                "贵州黔能矿业有限责任公司", "ROLE_ENTERPRISE", "ORG");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
    }
}
