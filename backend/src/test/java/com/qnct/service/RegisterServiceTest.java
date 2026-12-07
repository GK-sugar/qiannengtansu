package com.qnct.service;

import com.qnct.common.BizException;
import com.qnct.entity.SysHashChain;
import com.qnct.security.DataScopeContext;
import com.qnct.security.DataScopeContext.Scope;
import com.qnct.security.LoginUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 注册审批状态机边界：
 * - 重复活动申请 → 409
 * - 非当前状态审批 → 409
 * - 市局跨市 → 403；SELF 执法账号 → 403
 * - 国审通过角色缺失必须失败回滚，不能生成无法登录的账号
 */
@ExtendWith(MockitoExtension.class)
class RegisterServiceTest {

    @Mock
    private JdbcTemplate jdbc;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private HashChainService hashChain;

    private RegisterService service;
    private LoginUser operator;

    @BeforeEach
    void setUp() {
        service = new RegisterService(jdbc, passwordEncoder, hashChain);
        operator = new LoginUser(2L, "gov", "李处长", "gov", 1L,
                "贵州省生态环境厅", "ROLE_GOV", "ALL");
        DataScopeContext.clear();
    }

    @AfterEach
    void tearDown() {
        DataScopeContext.clear();
    }

    @Test
    void licenseFileWithoutUploadTokenIsRejected() {
        BizException error = assertThrows(BizException.class,
                () -> service.submit(formWithLicense(88L, null)));

        assertEquals(403, error.getCode());
        verify(jdbc, never()).update(contains("INSERT INTO sys_register_apply"), any(Object[].class));
    }

    @Test
    void licenseFileWithWrongUploadTokenIsRejected() {
        when(jdbc.queryForObject(anyString(), eq(Integer.class), any(Object[].class))).thenReturn(0);

        BizException error = assertThrows(BizException.class,
                () -> service.submit(formWithLicense(88L, 123L)));

        assertEquals(403, error.getCode());
        verify(jdbc, never()).update(contains("INSERT INTO sys_register_apply"), any(Object[].class));
    }

    @Test
    void duplicateActiveUsernameReturns409() {
        when(jdbc.queryForObject(contains("FROM sys_user WHERE username"), eq(Integer.class), any(Object[].class)))
                .thenReturn(0);
        when(jdbc.queryForObject(contains("FROM sys_register_apply WHERE username"), eq(Integer.class), any(Object[].class)))
                .thenReturn(1);

        BizException e = assertThrows(BizException.class, () -> service.submit(form()));

        assertEquals(409, e.getCode());
        assertEquals("该登录账号已有待审批的注册申请，请使用受理编号+手机号查询进度", e.getMessage());
    }

    @Test
    void concurrentDuplicateInsertReturns409() {
        when(jdbc.queryForObject(contains("FROM sys_user WHERE username"), eq(Integer.class), any(Object[].class)))
                .thenReturn(0);
        when(jdbc.queryForObject(contains("FROM sys_register_apply WHERE username"), eq(Integer.class), any(Object[].class)))
                .thenReturn(0);
        when(jdbc.queryForObject(contains("FROM sys_register_apply WHERE org_code"), eq(Integer.class), any(Object[].class)))
                .thenReturn(0);
        when(jdbc.queryForObject(contains("FROM sys_org WHERE org_code"), eq(Integer.class), any(Object[].class)))
                .thenReturn(0);
        when(passwordEncoder.encode(anyString())).thenReturn("$2a$10$hash");
        when(jdbc.update(contains("INSERT INTO sys_register_apply"), any(Object[].class)))
                .thenThrow(new org.springframework.dao.DuplicateKeyException("uk_reg_active_username"));

        BizException e = assertThrows(BizException.class, () -> service.submit(form()));

        assertEquals(409, e.getCode());
        assertEquals("该登录账号或机构已有待审批的注册申请，请勿重复提交", e.getMessage());
    }

    @Test
    void approveWrongStatusReturns409() {
        DataScopeContext.set(Scope.ALL, 1L, 2L, "gov");
        when(jdbc.queryForList(contains("FOR UPDATE"), any(Object[].class)))
                .thenReturn(List.of(applyRow(RegisterService.PENDING_NATIONAL, "贵阳市")));

        BizException e = assertThrows(BizException.class,
                () -> service.provinceApprove(1L, "同意", operator));

        assertEquals(409, e.getCode());
        assertEquals("该申请不在待省级审批状态（当前：待国家终审）", e.getMessage());
    }

    @Test
    void cityBureauCannotApproveAnotherCity() {
        DataScopeContext.set(Scope.REGION, 13L, 5L, "gov", "遵义市");
        Map<String, Object> org = new LinkedHashMap<>();
        org.put("province", "贵州省");
        org.put("city", "遵义市");
        org.put("parent_id", 1);
        when(jdbc.queryForList(contains("FROM sys_org WHERE id"), eq(13L))).thenReturn(List.of(org));
        when(jdbc.queryForList(contains("FOR UPDATE"), any(Object[].class)))
                .thenReturn(List.of(applyRow(RegisterService.PENDING_PROVINCE, "贵阳市")));

        BizException e = assertThrows(BizException.class,
                () -> service.provinceApprove(1L, "同意", operator));

        assertEquals(403, e.getCode());
        assertEquals("无权处理其他市州的注册申请", e.getMessage());
    }

    @Test
    void selfScopeCannotListRegistrations() {
        DataScopeContext.set(Scope.SELF, 11L, 18L, "gov", "贵阳市");

        BizException e = assertThrows(BizException.class, () -> service.list(null));

        assertEquals(403, e.getCode());
        assertEquals("无权处理注册审批", e.getMessage());
    }

    @Test
    void nationalApproveFailsWhenRoleMissing() {
        DataScopeContext.set(Scope.ALL, 999L, 7L, "national");
        when(jdbc.queryForList(contains("FOR UPDATE"), any(Object[].class)))
                .thenReturn(List.of(applyRow(RegisterService.PENDING_NATIONAL, "贵阳市")));
        when(jdbc.queryForList(contains("SELECT id FROM sys_user WHERE username"), eq(Long.class), any(Object[].class)))
                .thenReturn(List.of());
        when(jdbc.queryForObject(contains("FROM sys_org WHERE org_code"), eq(Integer.class), any(Object[].class)))
                .thenReturn(0);
        when(jdbc.update(contains("INSERT INTO sys_org"), any(Object[].class))).thenReturn(1);
        when(jdbc.queryForObject(contains("SELECT LAST_INSERT_ID()"), eq(Long.class)))
                .thenReturn(1016L, 19L);
        when(jdbc.queryForObject(contains("SELECT password_hash"), eq(String.class), any(Object[].class)))
                .thenReturn("$2a$10$hash");
        when(jdbc.update(contains("INSERT INTO sys_user"), any(Object[].class))).thenReturn(1);
        when(jdbc.queryForList(contains("FROM sys_role WHERE role_code"), eq(Long.class), any(Object[].class)))
                .thenReturn(List.of());

        BizException e = assertThrows(BizException.class,
                () -> service.nationalApprove(1L, "终审通过", operator));

        assertEquals(500, e.getCode());
        assertEquals("角色配置缺失（ENT_ADMIN），开通失败，请联系平台管理员", e.getMessage());
    }

    @Test
    void provinceApproveWritesChainOnHappyPath() {
        DataScopeContext.set(Scope.ALL, 1L, 2L, "gov");
        when(jdbc.queryForList(contains("FOR UPDATE"), any(Object[].class)))
                .thenReturn(List.of(applyRow(RegisterService.PENDING_PROVINCE, "贵阳市")));
        when(jdbc.update(contains("province_opinion"), any(Object[].class))).thenReturn(1);
        SysHashChain block = new SysHashChain();
        block.setBlockSeq(11L);
        block.setDataHash("hash-11");
        when(hashChain.append(eq("REGISTER"), eq(1L), anyString(), anyMap(), eq(2L))).thenReturn(block);
        when(jdbc.update(contains("hash_chain_seq"), any(Object[].class))).thenReturn(1);
        when(jdbc.queryForList(contains("FROM sys_register_apply WHERE id = ? LIMIT 1"), eq(1L)))
                .thenReturn(List.of(applyRow(RegisterService.PENDING_NATIONAL, "贵阳市")));

        Map<String, Object> result = service.provinceApprove(1L, "材料齐全", operator);

        assertEquals(RegisterService.PENDING_NATIONAL, result.get("status"));
        verify(hashChain).append(eq("REGISTER"), eq(1L), anyString(), anyMap(), eq(2L));
    }

    private RegisterService.ApplyForm form() {
        return new RegisterService.ApplyForm(
                "ENTERPRISE", "测试碳科技有限公司", "测试碳科", "91520100TEST000001",
                "张三", "张三", "13800001234", "test@example.com",
                "贵州省", "贵阳市", "观山湖区", "贵阳市观山湖区测试路 1 号",
                "新能源材料", "C3985", null, null,
                "regtest01", "Test12345", "张三");
    }

    private RegisterService.ApplyForm formWithLicense(Long fileId, Long token) {
        return new RegisterService.ApplyForm(
                "ENTERPRISE", "测试碳科技有限公司", "测试碳科", "91520100TEST000001",
                "张三", "张三", "13800001234", "test@example.com",
                "贵州省", "贵阳市", "观山湖区", "贵阳市观山湖区测试路 1 号",
                "新能源材料", "C3985", fileId, token,
                "regtest01", "Test12345", "张三");
    }

    private Map<String, Object> applyRow(String status, String city) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", 1L);
        row.put("applyNo", "REG-20261203-000001");
        row.put("orgType", "ENTERPRISE");
        row.put("orgName", "测试碳科技有限公司");
        row.put("shortName", "测试碳科");
        row.put("orgCode", "91520100TEST000001");
        row.put("legalPerson", "张三");
        row.put("contactName", "张三");
        row.put("contactPhone", "13800001234");
        row.put("email", "test@example.com");
        row.put("province", "贵州省");
        row.put("city", city);
        row.put("district", "观山湖区");
        row.put("address", "贵阳市观山湖区测试路 1 号");
        row.put("industryType", "新能源材料");
        row.put("industryCode", "C3985");
        row.put("username", "regtest01");
        row.put("realName", "张三");
        row.put("status", status);
        return row;
    }
}
