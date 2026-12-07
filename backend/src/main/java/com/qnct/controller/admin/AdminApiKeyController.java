package com.qnct.controller.admin;

import com.qnct.common.Result;
import com.qnct.security.SecurityUtils;
import com.qnct.service.OpenApiKeyService;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 超管端 · 开放 API Key 管理：
 *   列表（不返回 hash）、签发（明文仅返回一次）、吊销。
 * Key 只存 SHA-256，明文永不落库；限流与 scope 在 APIKeyAuthFilter 中校验。
 */
@RestController
@RequestMapping("/api/v1/admin/api-key")
public class AdminApiKeyController {

    private final OpenApiKeyService keyService;

    public AdminApiKeyController(OpenApiKeyService keyService) {
        this.keyService = keyService;
    }

    @GetMapping
    public Result<List<Map<String, Object>>> list(@RequestParam(required = false) Long orgId,
                                                  @RequestParam(required = false) String roleKey) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (var k : keyService.list(orgId, roleKey)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", k.getId());
            m.put("keyName", k.getKeyName());
            m.put("orgId", k.getOrgId());
            m.put("roleKey", k.getRoleKey());
            m.put("scope", k.getScope());
            m.put("rateLimitPerMin", k.getRateLimitPerMin());
            m.put("status", k.getStatus());
            m.put("expireTime", k.getExpireTime());
            m.put("remark", k.getRemark());
            m.put("createTime", k.getCreateTime());
            rows.add(m);
        }
        return Result.ok(rows);
    }

    @PostMapping
    public Result<Map<String, Object>> create(@RequestBody Map<String, Object> body) {
        String keyName = body.get("keyName") == null ? "" : String.valueOf(body.get("keyName")).trim();
        if (keyName.isEmpty()) return Result.fail(400, "请填写密钥名称");
        Long orgId;
        try {
            orgId = Long.valueOf(String.valueOf(body.get("orgId")));
        } catch (Exception e) {
            return Result.fail(400, "请选择归属机构（orgId）");
        }
        String roleKey = body.get("roleKey") == null ? "enterprise" : String.valueOf(body.get("roleKey"));
        String scope = body.get("scope") == null ? null : String.valueOf(body.get("scope"));
        Integer rate = null;
        try {
            if (body.get("rateLimitPerMin") != null) {
                rate = Integer.valueOf(String.valueOf(body.get("rateLimitPerMin")));
            }
        } catch (NumberFormatException ignored) {
        }
        String remark = body.get("remark") == null ? null : String.valueOf(body.get("remark"));
        LocalDateTime expireTime = null;
        Object rawExpire = body.get("expireTime");
        if (rawExpire != null && !String.valueOf(rawExpire).isBlank()) {
            String text = String.valueOf(rawExpire).trim().replace(' ', 'T');
            try {
                expireTime = text.length() == 10
                        ? LocalDate.parse(text).atTime(23, 59, 59)
                        : LocalDateTime.parse(text);
            } catch (Exception e) {
                return Result.fail(400, "过期时间格式应为 YYYY-MM-DD 或 YYYY-MM-DDTHH:mm:ss");
            }
            if (!expireTime.isAfter(LocalDateTime.now())) {
                return Result.fail(400, "过期时间必须晚于当前时间");
            }
        }
        return Result.ok(keyService.create(keyName, orgId, roleKey, scope, rate, remark,
                expireTime, SecurityUtils.userId()));
    }

    @PostMapping("/{id}/revoke")
    public Result<Map<String, Object>> revoke(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> body) {
        String reason = body == null || body.get("reason") == null ? "管理员吊销" : String.valueOf(body.get("reason"));
        boolean already = keyService.revoke(id, reason);
        return Result.ok(Map.of("revoked", true, "already", already));
    }
}
