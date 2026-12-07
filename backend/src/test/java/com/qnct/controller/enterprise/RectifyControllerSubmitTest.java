package com.qnct.controller.enterprise;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.entity.EntRectifyIssue;
import com.qnct.entity.SysHashChain;
import com.qnct.mapper.EntRectifyIssueMapper;
import com.qnct.security.LoginUser;
import com.qnct.service.HashChainService;
import com.qnct.service.LlmGateway;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RectifyControllerSubmitTest {

    private static final long ORG_ID = 1001L;
    private static final long USER_ID = 4L;
    private static final String ISSUE_NO = "ZG-2026-041";

    @Mock
    private LlmGateway llm;
    @Mock
    private HashChainService hashChain;
    @Mock
    private EntRectifyIssueMapper issueMapper;
    @Mock
    private ApplicationEventPublisher events;

    private RectifyController controller;

    @BeforeEach
    void setUp() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, EntRectifyIssue.class);
        LoginUser user = new LoginUser(USER_ID, "enterprise", "王矿长", "enterprise",
                ORG_ID, "贵州黔能矿业", "ROLE_ENTERPRISE", "ORG");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
        controller = new RectifyController(llm, hashChain, issueMapper, new ObjectMapper(), events);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void submitRejectsBlankIssueNo() {
        BizException error = assertThrows(BizException.class,
                () -> controller.submit(Map.of("plan", List.of())));

        assertEquals(400, error.getCode());
        verify(issueMapper, never()).insert(any(EntRectifyIssue.class));
    }

    @Test
    void submitRejectsUnknownIssue() {
        when(issueMapper.selectList(any())).thenReturn(List.of());

        BizException error = assertThrows(BizException.class,
                () -> controller.submit(Map.of("issueNo", "ZG-OTHER-999")));

        assertEquals(404, error.getCode());
    }

    @Test
    void submitRejectsOtherEnterpriseIssue() {
        when(issueMapper.selectList(any())).thenReturn(List.of(issue(1002L, "PENDING", null, null)));

        BizException error = assertThrows(BizException.class,
                () -> controller.submit(Map.of("issueNo", ISSUE_NO)));

        assertEquals(403, error.getCode());
    }

    @Test
    void submitRejectsClosedIssue() {
        when(issueMapper.selectList(any())).thenReturn(List.of(issue(ORG_ID, "已闭环", null, null)));

        BizException error = assertThrows(BizException.class,
                () -> controller.submit(Map.of("issueNo", ISSUE_NO)));

        assertEquals(409, error.getCode());
        verify(hashChain, never()).append(anyString(), any(), anyString(), any(), any());
    }

    @Test
    void duplicateSubmitIsIdempotent() {
        when(issueMapper.selectList(any())).thenReturn(List.of(
                issue(ORG_ID, "整改中", LocalDateTime.now(), 66L)));

        Result<Map<String, Object>> result = controller.submit(Map.of("issueNo", ISSUE_NO));

        assertEquals(0, result.getCode());
        assertEquals(true, result.getData().get("submitted"));
        assertEquals(true, result.getData().get("already"));
        assertEquals(66L, result.getData().get("blockSeq"));
        verify(hashChain, never()).append(anyString(), any(), anyString(), any(), any());
        verify(issueMapper, never()).updateById(any(EntRectifyIssue.class));
    }

    @Test
    void submitUpdatesOwnIssueAndWritesChainSeq() {
        EntRectifyIssue existing = issue(ORG_ID, "PENDING", null, null);
        when(issueMapper.selectList(any())).thenReturn(List.of(existing));
        SysHashChain block = new SysHashChain();
        block.setBlockSeq(77L);
        block.setDataHash("hash-77");
        when(hashChain.append(eq("RECTIFY"), eq(6701L), eq(ISSUE_NO), any(), eq(USER_ID)))
                .thenReturn(block);
        when(issueMapper.updateById(any(EntRectifyIssue.class))).thenReturn(1);

        Result<Map<String, Object>> result = controller.submit(Map.of(
                "issueNo", ISSUE_NO, "plan", List.of(Map.of("action", "更换计量设备")),
                "budget", List.of(Map.of("cat", "设备改造", "amount", 1000))));

        assertEquals(0, result.getCode());
        assertEquals(false, result.getData().get("already"));
        assertEquals(77L, result.getData().get("blockSeq"));
        verify(issueMapper).updateById(org.mockito.ArgumentMatchers.argThat(
                (EntRectifyIssue issue) -> issue.getHashChainSeq() == 77L
                        && issue.getSubmitTime() != null
                        && "RECTIFYING".equals(issue.getStatus())));
        verify(issueMapper, never()).insert(any(EntRectifyIssue.class));
        assertNotNull(existing.getPlanJson());
    }

    private EntRectifyIssue issue(Long orgId, String status, LocalDateTime submitTime, Long seq) {
        EntRectifyIssue issue = new EntRectifyIssue();
        issue.setId(6701L);
        issue.setIssueNo(ISSUE_NO);
        issue.setOrgId(orgId);
        issue.setStatus(status);
        issue.setSourceType("初审退回");
        issue.setTopic("原煤台账缺磅单");
        issue.setRiskLevel("HIGH");
        issue.setSubmitTime(submitTime);
        issue.setHashChainSeq(seq);
        return issue;
    }
}
