package com.qnct.security;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.qnct.common.Constants;
import com.qnct.entity.SysUser;
import com.qnct.mapper.SysUserMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 用户认证：优先 sys_user + BCrypt；仅开发/演示 profile 允许降级到内置演示口令。
 *   superadmin/admin888 · gov/gov888 · agency/agency888 · enterprise/ent888 · national/nat888
 */
@Slf4j
@Service
public class UserDetailsServiceImpl implements UserDetailsService {

    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JdbcTemplate jdbc;
    private final boolean demoFallback;

    private static final Map<String, LoginUser> DEMO = new HashMap<>();

    static {
        put(1L, "superadmin", "系统管理员", Constants.ROLE_ADMIN, Constants.AUTH_ADMIN,
                0L, "黔能碳溯平台", "ALL");
        put(2L, "gov", "李处长", Constants.ROLE_GOV, Constants.AUTH_GOV,
                1L, "贵州省生态环境厅", "REGION");
        put(3L, "agency", "陈主任", Constants.ROLE_AGENCY, Constants.AUTH_AGENCY,
                2L, "中环低碳国际核查中心", "ORG");
        put(4L, "enterprise", "王总", Constants.ROLE_ENTERPRISE, Constants.AUTH_ENTERPRISE,
                1001L, "贵州黔能矿业有限责任公司", "ORG");
        put(5L, "gov2", "张副处", Constants.ROLE_GOV, Constants.AUTH_GOV,
                1L, "贵州省生态环境厅", "REGION");
        put(6L, "ent2", "赵厂", Constants.ROLE_ENTERPRISE, Constants.AUTH_ENTERPRISE,
                1002L, "贵州中伟新能源材料有限公司", "ORG");
        put(7L, "national", "周司长", Constants.ROLE_NATIONAL, Constants.AUTH_NATIONAL,
                999L, "国家应对气候变化战略中心", "ALL");
    }

    private static void put(Long id, String username, String realName, String roleKey,
                            String authority, Long orgId, String orgName, String dataScope) {
        DEMO.put(username, new LoginUser(id, username, realName, roleKey, orgId, orgName, authority, dataScope));
    }

    public UserDetailsServiceImpl(SysUserMapper userMapper, PasswordEncoder passwordEncoder,
                                  JdbcTemplate jdbc,
                                  @Value("${app.auth.demo-fallback:false}") boolean demoFallback) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.jdbc = jdbc;
        this.demoFallback = demoFallback;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        SysUser db = findDbUser(username);
        if (db != null) {
            return toLoginUser(db);
        }
        LoginUser demo = DEMO.get(username);
        if (demoFallback && demo != null) {
            return demo;
        }
        throw new UsernameNotFoundException("用户不存在或已停用：" + username);
    }

    /** 管理员重置密码：正式环境直接更新 sys_user 的 BCrypt 哈希 */
    public void resetPassword(String username, String raw) {
        SysUser db = findDbUser(username);
        if (db != null) {
            db.setPassword(passwordEncoder.encode(raw));
            db.setUpdateTime(LocalDateTime.now());
            if (userMapper.updateById(db) <= 0) {
                throw new IllegalStateException("密码更新失败");
            }
            PWD_OVERRIDES.remove(username);
            return;
        }
        if (demoFallback && DEMO.containsKey(username)) {
            PWD_OVERRIDES.put(username, raw);
            return;
        }
        throw new UsernameNotFoundException("用户不存在：" + username);
    }

    /** 密码校验：sys_user BCrypt 优先；仅开发演示模式允许内置口令兜底 */
    public boolean checkPassword(String username, String raw) {
        SysUser db = findDbUser(username);
        if (db != null) {
            String hash = db.getPassword();
            if (hash != null && hash.startsWith("$2")) {
                try {
                    return passwordEncoder.matches(raw, hash);
                } catch (Exception e) {
                    log.warn("密码哈希校验失败：{}", e.getMessage());
                    return false;
                }
            }
        }
        if (!demoFallback) {
            return false;
        }
        String override = PWD_OVERRIDES.get(username);
        if (override != null) {
            return override.equals(raw);
        }
        return switch (username) {
            case "superadmin" -> Constants.DEV_ADMIN_PWD.equals(raw);
            case "gov", "gov2" -> Constants.DEV_GOV_PWD.equals(raw);
            case "agency" -> Constants.DEV_AGENCY_PWD.equals(raw);
            case "enterprise", "ent2" -> Constants.DEV_ENT_PWD.equals(raw);
            case "national" -> Constants.DEV_NATIONAL_PWD.equals(raw);
            default -> false;
        };
    }

    public static boolean isDemoUser(String username) {
        return DEMO.containsKey(username);
    }

    private SysUser findDbUser(String username) {
        try {
            return userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                    .eq(SysUser::getUsername, username)
                    .eq(SysUser::getStatus, "ENABLED")
                    .last("limit 1"));
        } catch (Exception e) {
            log.warn("读取 sys_user 失败：{}", e.getMessage());
            return null;
        }
    }

    private LoginUser toLoginUser(SysUser u) {
        String type = u.getUserType() == null ? "" : u.getUserType().toUpperCase();
        boolean national = "national".equals(u.getUsername()) || (u.getOrgId() != null && u.getOrgId() == 999L);
        String roleKey;
        String authority;
        String dataScope;
        switch (type) {
            case "ADMIN" -> {
                roleKey = Constants.ROLE_ADMIN;
                authority = Constants.AUTH_ADMIN;
                dataScope = "ALL";
            }
            case "GOV" -> {
                if (national) {
                    roleKey = Constants.ROLE_NATIONAL;
                    authority = Constants.AUTH_NATIONAL;
                    dataScope = "ALL";
                } else {
                    roleKey = Constants.ROLE_GOV;
                    authority = Constants.AUTH_GOV;
                    dataScope = "REGION";
                }
            }
            case "AGENCY" -> {
                roleKey = Constants.ROLE_AGENCY;
                authority = Constants.AUTH_AGENCY;
                dataScope = "ORG";
            }
            case "ENTERPRISE" -> {
                roleKey = Constants.ROLE_ENTERPRISE;
                authority = Constants.AUTH_ENTERPRISE;
                dataScope = "ORG";
            }
            default -> {
                roleKey = Constants.ROLE_ENTERPRISE;
                authority = Constants.AUTH_ENTERPRISE;
                dataScope = "ORG";
            }
        }
        String orgName = orgName(u.getOrgId());
        if ((orgName == null || orgName.isBlank())) {
            LoginUser demo = DEMO.get(u.getUsername());
            orgName = demo == null ? "" : demo.getOrgName();
        }
        return new LoginUser(u.getId(), u.getUsername(), u.getRealName(), roleKey,
                u.getOrgId(), orgName, authority, dataScope);
    }

    private String orgName(Long orgId) {
        if (orgId == null) {
            return "";
        }
        try {
            return jdbc.queryForObject("SELECT name FROM sys_org WHERE id = ? AND deleted = 0", String.class, orgId);
        } catch (Exception e) {
            return "";
        }
    }

    /** 开发/演示模式的管理员重置密码覆盖表（重启后失效） */
    private static final Map<String, String> PWD_OVERRIDES = new ConcurrentHashMap<>();
}
