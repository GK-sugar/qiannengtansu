package com.qnct.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 动态 RBAC：按用户聚合角色权限，向登录响应/接口拦截提供权限码。
 * 权限变更后调用 clearAll()，下次请求重新加载。
 */
@Slf4j
@Service
public class PermissionService {

    public record UserPerms(Set<String> codes, List<String> menuPaths) {}
    public record ApiRule(String code, String pattern) {}

    private final JdbcTemplate jdbc;
    private final Map<Long, UserPerms> userCache = new ConcurrentHashMap<>();
    private volatile List<ApiRule> apiRules;

    public PermissionService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public UserPerms userPerms(Long userId) {
        if (userId == null) return new UserPerms(Set.of(), List.of());
        UserPerms cached = userCache.get(userId);
        if (cached != null) return cached;
        Set<String> codes = new LinkedHashSet<>();
        List<String> menus = new ArrayList<>();
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT DISTINCT p.perm_code, p.perm_type, p.route_path "
                            + "FROM sys_user_role ur "
                            + "JOIN sys_role_permission rp ON rp.role_id = ur.role_id "
                            + "JOIN sys_permission p ON p.id = rp.permission_id "
                            + "WHERE ur.user_id = ? AND p.status = 'ENABLED' AND p.deleted = 0 "
                            + "ORDER BY p.perm_code", userId);
            for (Map<String, Object> row : rows) {
                String code = row.get("perm_code") == null ? "" : String.valueOf(row.get("perm_code"));
                if (!code.isBlank()) codes.add(code);
                if ("MENU".equals(String.valueOf(row.get("perm_type")))
                        && row.get("route_path") != null) {
                    menus.add(String.valueOf(row.get("route_path")));
                }
            }
        } catch (Exception e) {
            log.warn("加载用户权限失败 userId={}：{}", userId, e.getMessage());
        }
        UserPerms perms = new UserPerms(Set.copyOf(codes), List.copyOf(menus));
        userCache.put(userId, perms);
        return perms;
    }

    /** 接口规则（登录/展示等非鉴权路径可用；失败返回空）。 */
    public List<ApiRule> apiRules() {
        try {
            return apiRulesOrThrow();
        } catch (Exception e) {
            log.warn("加载接口权限失败：{}", e.getMessage());
            return List.of();
        }
    }

    /** 接口鉴权专用：权限表加载失败直接抛出，由拦截器 fail-closed。 */
    public List<ApiRule> apiRulesOrThrow() {
        List<ApiRule> cached = apiRules;
        if (cached != null) return cached;
        List<ApiRule> loaded = new ArrayList<>();
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT perm_code, route_path FROM sys_permission "
                        + "WHERE perm_type = 'API' AND status = 'ENABLED' AND deleted = 0 "
                        + "AND route_path IS NOT NULL ORDER BY id");
        for (Map<String, Object> row : rows) {
            String code = row.get("perm_code") == null ? "" : String.valueOf(row.get("perm_code"));
            String pattern = row.get("route_path") == null ? "" : String.valueOf(row.get("route_path"));
            if (!code.isBlank() && !pattern.isBlank()) {
                loaded.add(new ApiRule(code, pattern));
            }
        }
        apiRules = List.copyOf(loaded);
        return apiRules;
    }

    public void clearAll() {
        userCache.clear();
        apiRules = null;
    }
}
