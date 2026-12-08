package com.qnct.controller.national;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.entity.NatFinalIssue;
import com.qnct.mapper.NatFinalIssueMapper;
import com.qnct.security.LoginUser;
import com.qnct.service.PassportService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 国家级终审回归测试：
 *   - 已存在的 PENDING 记录必须更新，不能因唯一键 application_no 再次 insert；
 *   - 通过时必须把 passport_application.id 传给签发服务；
 *   - 不存在申请单 / 已签发 / 非 PENDING 状态必须拒绝，不能静默发证。
 */
@ExtendWith(MockitoExtension.class)
class NationalFinalIssueControllerTest {

    private static final long USER_ID = 9L;
    private static final long ORG_ID = 1001L;
    private static final long APPLICATION_ID = 5641L;
    private static final String APPLICATION_NO = "SQ-2026-0041";

    @Mock
    private NatFinalIssueMapper finalIssueMapper;
    @Mock
    private PassportService passportService;
    @Mock
    private JdbcTemplate jdbc;

    private NationalFinalIssueController controller;

    @BeforeEach
    void setUp() {
        LoginUser user = new LoginUser(USER_ID, "national", "周司长", "national",
                999L, "国家中心", "ROLE_NATIONAL", "ALL");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
        controller = new NationalFinalIssueController(finalIssueMapper, passportService, jdbc);
        lenient().when(jdbc.queryForList(contains("FROM nat_final_issue"), eq(Long.class), eq(APPLICATION_NO)))
                .thenReturn(List.of(11L));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void approveUpdatesExistingPendingRecordAndIssuesPassport() {
        NatFinalIssue pending = pendingRecord();
        when(finalIssueMapper.selectOne(any())).thenReturn(pending);
        when(jdbc.queryForList(contains("FROM passport_application"), eq(APPLICATION_NO)))
                .thenReturn(List.of(Map.of("id", APPLICATION_ID, "org_id", ORG_ID,
                        "status", "PENDING_NATIONAL")));

        Map<String, Object> issued = new LinkedHashMap<>();
        issued.put("passportNo", "QN-PP-2026-0100");
        issued.put("verifyToken", "token-0100");
        issued.put("hashChainSeq", 501L);
        issued.put("hashValue", "chain-hash");
        issued.put("validFrom", "2026-12-05");
        issued.put("validTo", "2027-12-05");
        when(passportService.issue(eq(ORG_ID), eq(APPLICATION_ID), eq("精煤（洗选产品）"),
                eq("ISO 14067 / CBAM"), any(), any(), anyString(), eq(USER_ID)))
                .thenReturn(issued);

        Result<Map<String, Object>> result = controller.decide(
                Map.of("applicationNo", APPLICATION_NO, "approval", "true"));

        assertEquals(0, result.getCode());
        assertNotNull(result.getData());
        assertEquals("APPROVED", result.getData().get("status"));
        assertEquals("QN-PP-2026-0100", result.getData().get("passportNo"));
        assertEquals("token-0100", result.getData().get("verifyToken"));

        // nat_final_issue 存 tCO2e，签发服务必须收到 kgCO2e
        ArgumentCaptor<BigDecimal> totalCaptor = ArgumentCaptor.forClass(BigDecimal.class);
        ArgumentCaptor<BigDecimal> intensityCaptor = ArgumentCaptor.forClass(BigDecimal.class);
        verify(passportService).issue(eq(ORG_ID), eq(APPLICATION_ID), eq("精煤（洗选产品）"),
                eq("ISO 14067 / CBAM"), totalCaptor.capture(), intensityCaptor.capture(),
                anyString(), eq(USER_ID));
        assertEquals(0, totalCaptor.getValue().compareTo(new BigDecimal("3842750")));
        assertEquals(0, intensityCaptor.getValue().compareTo(new BigDecimal("184.2")));

        // 已有 PENDING 行只能 update，不能再次 insert 触发 uk_nat_issue_app 冲突
        verify(finalIssueMapper, never()).insert(any(NatFinalIssue.class));
        ArgumentCaptor<NatFinalIssue> captor = ArgumentCaptor.forClass(NatFinalIssue.class);
        verify(finalIssueMapper).updateById(captor.capture());
        NatFinalIssue updated = captor.getValue();
        assertEquals(11L, updated.getId());
        assertEquals("APPROVED", updated.getStatus());
        assertEquals("QN-PP-2026-0100", updated.getPassportNo());
        assertEquals("token-0100", updated.getVerifyToken());
        assertEquals(501L, updated.getHashChainSeq());
        assertNotNull(updated.getIssueTime());

        // 护照申请状态与签发时间必须回写，避免终审通过后申请单仍停留在旧状态
        verify(jdbc).update(contains("UPDATE passport_application SET status='ISSUED'"),
                any(), eq(APPLICATION_NO));
    }

    @Test
    void pendingOnlyListsApplicationsAwaitingNationalReview() {
        when(finalIssueMapper.selectList(any())).thenReturn(List.of());

        Result<List<Map<String, Object>>> result = controller.pending();

        assertEquals(0, result.getCode());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<QueryWrapper<NatFinalIssue>> captor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(finalIssueMapper).selectList(captor.capture());
        String sql = captor.getValue().getSqlSegment();
        assertTrue(sql.contains("PENDING_NATIONAL"), sql);
        assertTrue(sql.contains("status"), sql);
    }

    @Test
    void approveRejectsWhenApplicationIsMissing() {
        when(finalIssueMapper.selectOne(any())).thenReturn(pendingRecord());
        when(jdbc.queryForList(contains("FROM passport_application"), eq(APPLICATION_NO)))
                .thenReturn(List.of());

        BizException e = assertThrows(BizException.class, () -> controller.decide(
                Map.of("applicationNo", APPLICATION_NO, "approval", "true")));

        assertEquals(400, e.getCode());
        verify(passportService, never()).issue(any(), any(), anyString(), anyString(),
                any(), any(), anyString(), any());
    }

    @Test
    void approveRejectsAlreadyApprovedRecord() {
        NatFinalIssue approved = pendingRecord();
        approved.setStatus("APPROVED");
        when(finalIssueMapper.selectOne(any())).thenReturn(approved);

        Result<Map<String, Object>> result = controller.decide(
                Map.of("applicationNo", APPLICATION_NO, "approval", "true"));

        assertEquals(409, result.getCode());
        verify(passportService, never()).issue(any(), any(), anyString(), anyString(),
                any(), any(), anyString(), any());
        verify(finalIssueMapper, never()).updateById(any(NatFinalIssue.class));
    }

    @Test
    void approveRejectsWhenLockedFinalIssueRowIsMissing() {
        when(jdbc.queryForList(contains("FROM nat_final_issue"), eq(Long.class), eq(APPLICATION_NO)))
                .thenReturn(List.of());

        Result<Map<String, Object>> result = controller.decide(
                Map.of("applicationNo", APPLICATION_NO, "approval", "true"));

        assertEquals(404, result.getCode());
        verify(passportService, never()).issue(any(), any(), anyString(), anyString(),
                any(), any(), anyString(), any());
    }

    @Test
    void approveSyncsQueueWhenPassportAlreadyExists() {
        when(finalIssueMapper.selectOne(any())).thenReturn(pendingRecord());
        when(jdbc.queryForList(contains("FROM passport_application"), eq(APPLICATION_NO)))
                .thenReturn(List.of(Map.of("id", APPLICATION_ID, "org_id", ORG_ID, "status", "ISSUED")));
        LocalDateTime issuedAt = LocalDateTime.of(2026, 11, 25, 16, 0);
        when(jdbc.queryForList(contains("FROM carbon_passport"), eq(APPLICATION_ID)))
                .thenReturn(List.of(Map.of("id", 6004L, "passport_no", "QN-PP-2026-0041",
                        "verify_token", "token-0041", "signer_name", "国家应对气候变化战略中心 · 周司长",
                        "issue_time", issuedAt)));
        when(jdbc.queryForList(contains("FROM sys_hash_chain"), eq(Long.class), eq(6004L)))
                .thenReturn(List.of(483L));

        Result<Map<String, Object>> result = controller.decide(
                Map.of("applicationNo", APPLICATION_NO, "approval", "true"));

        assertEquals(409, result.getCode());
        assertTrue(result.getMsg().contains("QN-PP-2026-0041"));
        verify(passportService, never()).issue(any(), any(), anyString(), anyString(),
                any(), any(), anyString(), any());

        ArgumentCaptor<NatFinalIssue> captor = ArgumentCaptor.forClass(NatFinalIssue.class);
        verify(finalIssueMapper).updateById(captor.capture());
        NatFinalIssue synced = captor.getValue();
        assertEquals("APPROVED", synced.getStatus());
        assertEquals("QN-PP-2026-0041", synced.getPassportNo());
        assertEquals("token-0041", synced.getVerifyToken());
        assertEquals(483L, synced.getHashChainSeq());
        assertEquals(issuedAt, synced.getIssueTime());
        // 已签发申请只同步队列，不得再次回写申请状态为 ISSUED
        verify(jdbc, never()).update(contains("UPDATE passport_application SET status='ISSUED'"),
                any(), anyString());
    }

    @Test
    void approveRejectsApplicationNotYetReviewedByAgency() {
        when(finalIssueMapper.selectOne(any())).thenReturn(pendingRecord());
        when(jdbc.queryForList(contains("FROM passport_application"), eq(APPLICATION_NO)))
                .thenReturn(List.of(Map.of("id", APPLICATION_ID, "org_id", ORG_ID, "status", "PENDING_GOV")));

        Result<Map<String, Object>> result = controller.decide(
                Map.of("applicationNo", APPLICATION_NO, "approval", "true"));

        assertEquals(409, result.getCode());
        assertTrue(result.getMsg().contains("PENDING_GOV"));
        verify(passportService, never()).issue(any(), any(), anyString(), anyString(),
                any(), any(), anyString(), any());
        verify(finalIssueMapper, never()).updateById(any(NatFinalIssue.class));
    }

    @Test
    void rejectUpdatesExistingPendingRecordWithoutIssuingPassport() {
        when(finalIssueMapper.selectOne(any())).thenReturn(pendingRecord());
        when(jdbc.queryForList(contains("FROM passport_application"), eq(APPLICATION_NO)))
                .thenReturn(List.of(Map.of("id", APPLICATION_ID, "org_id", ORG_ID,
                        "status", "PENDING_NATIONAL")));

        Result<Map<String, Object>> result = controller.decide(
                Map.of("applicationNo", APPLICATION_NO, "approval", "false", "rejectReason", "材料不符"));

        assertEquals(0, result.getCode());
        assertEquals("REJECTED", result.getData().get("status"));
        assertEquals("材料不符", result.getData().get("rejectReason"));

        verify(passportService, never()).issue(any(), any(), anyString(), anyString(),
                any(), any(), anyString(), any());
        ArgumentCaptor<NatFinalIssue> captor = ArgumentCaptor.forClass(NatFinalIssue.class);
        verify(finalIssueMapper).updateById(captor.capture());
        assertEquals("REJECTED", captor.getValue().getStatus());
    }

    private NatFinalIssue pendingRecord() {
        NatFinalIssue rec = new NatFinalIssue();
        rec.setId(11L);
        rec.setApplicationNo(APPLICATION_NO);
        rec.setOrgId(ORG_ID);
        rec.setEntName("贵州黔能矿业有限责任公司");
        rec.setProductName("精煤（洗选产品）");
        rec.setPeriod("2026-Q3");
        rec.setAgencyConclusion("PASSED");
        rec.setStatus("PENDING");
        rec.setTotalCo2e(new BigDecimal("3842.75"));
        rec.setIntensity(new BigDecimal("0.1842"));
        return rec;
    }
}
