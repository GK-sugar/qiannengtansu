package com.qnct.service.impl;

import com.qnct.entity.SysApiKey;
import com.qnct.mapper.SysApiKeyMapper;
import com.qnct.service.OpenApiKeyService;
import com.qnct.util.Sha256Util;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class OpenApiKeyServiceImpl implements OpenApiKeyService {

    private final SysApiKeyMapper mapper;
    @Qualifier("jdbcTemplate")
    private final JdbcTemplate jdbc;
    private final SecureRandom rand = new SecureRandom();

    public OpenApiKeyServiceImpl(SysApiKeyMapper mapper, JdbcTemplate jdbc) {
        this.mapper = mapper;
        this.jdbc = jdbc;
    }

    @Override
    public String sha256(String raw) {
        return com.qnct.util.Sha256Util.hex(raw);
    }

    @Override
    public Map<String, Object> create(String keyName, Long orgId, String roleKey, String scope,
                                      Integer rateLimitPerMin, String remark,
                                      java.time.LocalDateTime expireTime, Long createBy) {
        // 生成 32 字符随机 key（base36，避免特殊字符）
        StringBuilder sb = new StringBuilder("qnct_");
        for (int i = 0; i < 32; i++) sb.append(Character.toChars('a' + rand.nextInt(26) + (rand.nextInt(2) == 0 ? 0 : -32))[0]);
        // 简化：只用 base36
        sb.setLength(0);
        sb.append("qnct_");
        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789abcdefghijklmnopqrstuvwxyz";
        for (int i = 0; i < 32; i++) sb.append(alphabet.charAt(rand.nextInt(alphabet.length())));
        String raw = sb.toString();

        SysApiKey row = new SysApiKey();
        row.setKeyName(keyName);
        row.setApiKeyHash(sha256(raw));
        row.setOrgId(orgId);
        row.setRoleKey(roleKey);
        row.setScope(scope == null || scope.isBlank() ? "open:read,open:passport,open:verify" : scope);
        row.setRateLimitPerMin(rateLimitPerMin == null ? 600 : rateLimitPerMin);
        row.setStatus("ACTIVE");
        row.setExpireTime(expireTime == null
                ? java.time.LocalDateTime.now().plusDays(365) : expireTime);
        row.setRemark(remark);
        row.setCreateBy(createBy);
        mapper.insert(row);

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("keyId", row.getId());
        resp.put("apiKey", raw);
        resp.put("expireTime", row.getExpireTime());
        resp.put("scope", row.getScope());
        resp.put("tip", "明文只显示一次，请妥善保管。");
        return resp;
    }

    @Override
    public SysApiKey resolve(String rawKey) {
        String hash = sha256(rawKey);
        SysApiKey key = mapper.selectOne(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<SysApiKey>()
                .eq(SysApiKey::getApiKeyHash, hash)
                .eq(SysApiKey::getStatus, "ACTIVE")
                .last("limit 1"));
        if (key == null) {
            return null;
        }
        if (key.getExpireTime() != null && !key.getExpireTime().isAfter(java.time.LocalDateTime.now())) {
            try {
                jdbc.update("UPDATE sys_api_key SET status='EXPIRED', update_time=NOW() "
                        + "WHERE id=? AND status='ACTIVE'", key.getId());
            } catch (Exception ignore) {
                // 懒过期标记失败不阻断鉴权，仍按过期拒绝
            }
            return null;
        }
        return key;
    }

    @Override
    public void invoke(Long keyId, String path) {
        try {
            String summary = path == null ? "" : (path.length() > 500 ? path.substring(0, 500) : path);
            jdbc.update("INSERT INTO sys_api_invoke_log (api_type, biz_type, org_id, request_summary, success, create_time) "
                            + "SELECT 'OPEN_API', 'OPEN_CALL', k.org_id, ?, 1, NOW() FROM sys_api_key k WHERE k.id = ?",
                    summary, keyId);
        } catch (Exception ignore) {
            // 审计日志写入失败不阻断开放 API 调用
        }
    }

    @Override
    public List<SysApiKey> list(Long orgId, String roleKey) {
        return mapper.selectList(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<SysApiKey>()
                .eq(orgId != null, SysApiKey::getOrgId, orgId)
                .eq(roleKey != null, SysApiKey::getRoleKey, roleKey)
                .orderByDesc(SysApiKey::getCreateTime));
    }

    @Override
    public boolean revoke(Long id, String reason) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT status FROM sys_api_key WHERE id=?", id);
        if (rows.isEmpty()) {
            throw new com.qnct.common.BizException(404, "API Key 不存在");
        }
        if ("DISABLED".equals(String.valueOf(rows.get(0).get("status")))) {
            return true;
        }
        jdbc.update("UPDATE sys_api_key SET status='DISABLED', "
                        + "remark=CONCAT(IFNULL(remark,''), ' | REVOKED(', ?, ')'), update_time=NOW() WHERE id=?",
                reason, id);
        return false;
    }
}
