package com.qnct.controller;

import com.qnct.controller.enterprise.CarbonCalcController;
import com.qnct.controller.enterprise.FinanceController;
import com.qnct.common.Result;
import com.qnct.entity.SysHashChain;
import com.qnct.mapper.FinCreditApplyMapper;
import com.qnct.security.LoginUser;
import com.qnct.service.CarbonCalcService;
import com.qnct.service.CreditScoreService;
import com.qnct.service.HashChainService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EnterpriseUpstreamParityTest {

    private final CarbonCalcService calcService = mock(CarbonCalcService.class);
    private final HashChainService hashChain = mock(HashChainService.class);
    private final CreditScoreService credit = mock(CreditScoreService.class);
    private final FinCreditApplyMapper applyMapper = mock(FinCreditApplyMapper.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final CarbonCalcController calcController = new CarbonCalcController(calcService, hashChain);
    private final FinanceController financeController = new FinanceController(credit, applyMapper, events);

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void sealAcceptsExistingFrontendSnapshotWithoutTaskId() {
        authenticate();
        SysHashChain block = new SysHashChain();
        block.setBlockSeq(451L);
        block.setDataHash("hash");
        when(hashChain.append(eq("CARBON_RESULT"), anyLong(), eq("CR-2026-10"), anyMap(), eq(4L)))
                .thenReturn(block);
        Map<String, Object> snapshot = new HashMap<>();
        snapshot.put("period", "2026-10");
        snapshot.put("total", "7380.65 kgCO2e");

        Result<Map<String, Object>> result = calcController.seal(snapshot);

        assertEquals(0, result.getCode());
        assertEquals(Boolean.TRUE, result.getData().get("sealed"));
        ArgumentCaptor<Map<String, Object>> payload = ArgumentCaptor.forClass(Map.class);
        verify(hashChain).append(eq("CARBON_RESULT"), anyLong(), eq("CR-2026-10"), payload.capture(), eq(4L));
        assertEquals(1001L, payload.getValue().get("orgId"));
    }

    @Test
    void financeProfileKeepsUpstreamRealtimeScore() {
        authenticate();
        Map<String, Object> expected = Map.of("score", 92, "radar", List.of(88, 81, 95));
        when(credit.profileForOrg(1001L, 30_000_000L)).thenReturn(expected);

        Result<Map<String, Object>> result = financeController.profile();

        assertEquals(0, result.getCode());
        assertSame(expected, result.getData());
        verify(credit).profileForOrg(1001L, 30_000_000L);
    }

    @Test
    void identityRemainsFailClosedForSeal() {
        Map<String, Object> snapshot = new HashMap<>();
        snapshot.put("period", "2026-10");
        assertThrows(AuthenticationCredentialsNotFoundException.class, () -> calcController.seal(snapshot));
    }

    private void authenticate() {
        LoginUser user = new LoginUser(4L, "enterprise", "王总", "enterprise", 1001L,
                "贵州黔能矿业有限责任公司", "ROLE_ENTERPRISE", "ORG");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
    }
}
