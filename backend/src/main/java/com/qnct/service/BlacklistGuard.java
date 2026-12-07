package com.qnct.service;

import com.qnct.common.BizException;
import com.qnct.security.LoginUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 国家黑名单冻结校验：登录与非只读业务请求统一拦截。
 * 黑名单记录可能只有企业名称（org_id 为空），因此同时按 org_id 与名称匹配。
 */
@Service
public class BlacklistGuard {

    private final JdbcTemplate jdbc;

    public BlacklistGuard(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean isFrozen(Long orgId, String orgName) {
        List<Integer> rows = jdbc.queryForList("""
                SELECT 1 FROM nat_blacklist
                WHERE deleted = 0 AND penalty_status = 'FROZEN'
                  AND ((org_id IS NOT NULL AND org_id <> 0 AND org_id = ?)
                       OR (ent_name = ? AND (org_id IS NULL OR org_id = 0)))
                LIMIT 1
                """, Integer.class, orgId == null ? 0L : orgId, orgName == null ? "" : orgName);
        return !rows.isEmpty();
    }

    public void checkLogin(LoginUser user) {
        if (user != null && "enterprise".equals(user.getRoleKey())
                && isFrozen(user.getOrgId(), user.getOrgName())) {
            throw new BizException(403, "企业已被列入黑名单并冻结，登录已拒绝，请联系监管部门");
        }
    }

    public void checkWrite(LoginUser user) {
        if (user != null && "enterprise".equals(user.getRoleKey())
                && isFrozen(user.getOrgId(), user.getOrgName())) {
            throw new BizException(403, "企业已被列入黑名单并冻结，禁止写操作");
        }
    }
}
