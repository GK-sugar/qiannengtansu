package com.qnct.audit;

import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;

import java.util.List;
import java.util.Map;

/**
 * 字段级快照规则注册表。
 * 只覆盖“确实修改业务数据”的接口；未命中的写请求仍由 AuditLogFilter 记录请求级审计日志。
 */
@Component
public class AuditSnapshotRegistry {

    private final AntPathMatcher matcher = new AntPathMatcher();

    private final List<AuditSnapshotRule> rules = List.of(
            // ---------- 超管：RBAC ----------
            AuditSnapshotRule.update("PUT", "/api/v1/admin/rbac/users/{id}/status",
                    "RBAC", "UPDATE_USER_STATUS", "SYS_USER", "sys_user",
                    "id,username,real_name,status", AuditSnapshotRule.IdSource.PATH, "id", "id"),
            AuditSnapshotRule.aggregate("POST", "/api/v1/admin/rbac/users/{id}/roles",
                    "RBAC", "BIND_USER_ROLES", "SYS_USER_ROLE",
                    "SELECT user_id, GROUP_CONCAT(role_id ORDER BY role_id) AS role_ids "
                            + "FROM sys_user_role WHERE user_id = ? GROUP BY user_id",
                    AuditSnapshotRule.IdSource.PATH, "id"),
            AuditSnapshotRule.create("POST", "/api/v1/admin/rbac/roles",
                    "RBAC", "CREATE_ROLE", "SYS_ROLE"),

            // ---------- 超管：数据字典与配置 ----------
            AuditSnapshotRule.update("PUT", "/api/v1/admin/dict/config",
                    "DICT", "UPDATE_CONFIG", "SYS_CONFIG", "sys_config",
                    "id,config_key,config_value,config_desc,is_secret", AuditSnapshotRule.IdSource.BODY, "id", "id"),
            AuditSnapshotRule.update("PUT", "/api/v1/admin/dict/items/{id}",
                    "DICT", "UPDATE_DICT_ITEM", "SYS_DICT_ITEM", "sys_dict_item",
                    "id,dict_code,item_label,item_value,sort,enabled", AuditSnapshotRule.IdSource.PATH, "id", "id"),
            AuditSnapshotRule.update("DELETE", "/api/v1/admin/dict/items/{id}",
                    "DICT", "DELETE_DICT_ITEM", "SYS_DICT_ITEM", "sys_dict_item",
                    "id,dict_code,item_label,item_value,sort,enabled", AuditSnapshotRule.IdSource.PATH, "id", "id"),

            // ---------- 省厅：因子库 ----------
            AuditSnapshotRule.update("POST", "/api/v1/gov/factors/{id}/activate",
                    "FACTOR", "ACTIVATE_FACTOR", "EMISSION_FACTOR", "emission_factor",
                    "id,factor_code,factor_name,factor_value,unit,version,status,audit_by,audit_time",
                    AuditSnapshotRule.IdSource.PATH, "id", "id"),
            AuditSnapshotRule.update("POST", "/api/v1/gov/factors/{id}/rollback",
                    "FACTOR", "ROLLBACK_FACTOR", "EMISSION_FACTOR", "emission_factor",
                    "id,factor_code,factor_name,factor_value,unit,version,status,audit_by,audit_time",
                    AuditSnapshotRule.IdSource.PATH, "id", "id"),

            // ---------- 省厅：核查发现项 ----------
            AuditSnapshotRule.update("POST", "/api/v1/gov/verification/findings/{id}/close",
                    "VERIFICATION", "CLOSE_FINDING", "GOV_VERIFICATION_FINDING", "gov_verification_finding",
                    "id,task_no,category,content,risk,owner,deadline,status",
                    AuditSnapshotRule.IdSource.PATH, "id", "id"),

            // ---------- 企业：护照与整改 ----------
            AuditSnapshotRule.update("POST", "/api/v1/enterprise/passport/submit/{passportNo}",
                    "PASSPORT", "SUBMIT_PASSPORT", "PASSPORT_APPLICATION", "passport_application",
                    "id,application_no,org_id,product_id,data_package_id,product_name,standard,status,submit_time",
                    AuditSnapshotRule.IdSource.PATH, "passportNo", "application_no"),
            AuditSnapshotRule.update("POST", "/api/v1/enterprise/rectify/submit",
                    "RECTIFY", "SUBMIT_RECTIFY", "ENT_RECTIFY_ISSUE", "ent_rectify_issue",
                    "id,issue_no,org_id,source_type,topic,risk_level,status,hash_chain_seq,submit_time",
                    AuditSnapshotRule.IdSource.BODY, "issueNo", "issue_no"),

            // ---------- 国家级：黑名单、终审、CBAM 证书 ----------
            AuditSnapshotRule.update("POST", "/api/v1/national/blacklist/freeze",
                    "BLACKLIST", "FREEZE_ORG", "NAT_BLACKLIST", "nat_blacklist",
                    "id,ent_name,reason,severity,penalty_status,source,evidence_no",
                    AuditSnapshotRule.IdSource.BODY, "id", "id"),
            AuditSnapshotRule.update("POST", "/api/v1/national/blacklist/release",
                    "BLACKLIST", "RELEASE_ORG", "NAT_BLACKLIST", "nat_blacklist",
                    "id,ent_name,reason,severity,penalty_status,source,evidence_no",
                    AuditSnapshotRule.IdSource.BODY, "id", "id"),
            AuditSnapshotRule.update("POST", "/api/v1/national/issuance/decide",
                    "NATIONAL_ISSUE", "DECIDE_ISSUANCE", "NAT_FINAL_ISSUE", "nat_final_issue",
                    "id,application_no,passport_no,ent_name,status,hash_chain_seq",
                    AuditSnapshotRule.IdSource.BODY, "applicationNo", "application_no"),
            AuditSnapshotRule.create("POST", "/api/v1/national/cbam/cert/issue",
                    "CBAM_CERT", "ISSUE_CERT", "CBAM_CERTIFICATE"),
            AuditSnapshotRule.update("POST", "/api/v1/national/cbam/cert/{id}/revoke",
                    "CBAM_CERT", "REVOKE_CERT", "CBAM_CERTIFICATE", "cbam_certificate",
                    "id,cert_no,status,revoke_reason", AuditSnapshotRule.IdSource.PATH, "id", "id")
    );

    /**
     * 匹配当前写请求。
     *
     * @param body JSON 请求体（Map/List/标量），非 JSON 请求传 null
     */
    public MatchedRule match(String method, String path, Object body) {
        for (AuditSnapshotRule rule : rules) {
            if (!rule.method().equalsIgnoreCase(method) || !matcher.match(rule.pathPattern(), path)) {
                continue;
            }
            String key = extractKey(rule, path, body);
            return new MatchedRule(rule, key);
        }
        return null;
    }

    private String extractKey(AuditSnapshotRule rule, String path, Object body) {
        if (rule.mode() == AuditSnapshotRule.SnapshotMode.CREATE) {
            return null;
        }
        if (rule.idSource() == AuditSnapshotRule.IdSource.PATH) {
            Map<String, String> vars = matcher.extractUriTemplateVariables(rule.pathPattern(), path);
            String value = vars.get(rule.idName());
            return value == null || value.isBlank() ? null : value;
        }
        if (rule.idSource() == AuditSnapshotRule.IdSource.BODY) {
            if (!(body instanceof Map<?, ?> map)) {
                return null;
            }
            Object value = map.get(rule.idName());
            return value == null ? null : String.valueOf(value);
        }
        return null;
    }

    public List<AuditSnapshotRule> rules() {
        return rules;
    }

    public record MatchedRule(AuditSnapshotRule rule, String resourceKey) {
    }
}
