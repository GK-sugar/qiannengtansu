package com.qnct.security;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.qnct.common.Constants;
import com.qnct.entity.SysOrg;
import com.qnct.entity.SysRole;
import com.qnct.entity.SysUser;
import com.qnct.entity.SysUserRole;
import com.qnct.mapper.SysOrgMapper;
import com.qnct.mapper.SysRoleMapper;
import com.qnct.mapper.SysUserMapper;
import com.qnct.mapper.SysUserRoleMapper;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 数据库认证：用户、角色和组织必须存在且启用，密码统一使用 Spring Security BCrypt。
 * 数据访问异常原样向上抛出，不能降级为演示账号或伪装成认证失败。
 */
@Service
public class UserDetailsServiceImpl implements UserDetailsService {

    private static final String ENABLED = "ENABLED";

    /** 多角色优先级固定为：超管 > 国家 > 省厅 > 核查机构 > 企业。 */
    private static final List<RoleMapping> ROLE_MAPPINGS = List.of(
            new RoleMapping(0, "SUPER_ADMIN", Constants.ROLE_ADMIN, Constants.AUTH_ADMIN),
            new RoleMapping(1, "NATIONAL_REVIEWER", Constants.ROLE_NATIONAL, Constants.AUTH_NATIONAL),
            new RoleMapping(2, "GOV_ADMIN", Constants.ROLE_GOV, Constants.AUTH_GOV),
            new RoleMapping(3, "GOV_REVIEWER", Constants.ROLE_GOV, Constants.AUTH_GOV),
            new RoleMapping(4, "GOV_INSPECTOR", Constants.ROLE_GOV, Constants.AUTH_GOV),
            new RoleMapping(5, "AGENCY_REVIEWER", Constants.ROLE_AGENCY, Constants.AUTH_AGENCY),
            new RoleMapping(6, "ENT_ADMIN", Constants.ROLE_ENTERPRISE, Constants.AUTH_ENTERPRISE),
            new RoleMapping(7, "ENT_USER", Constants.ROLE_ENTERPRISE, Constants.AUTH_ENTERPRISE));

    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysRoleMapper roleMapper;
    private final SysOrgMapper orgMapper;
    private final PasswordEncoder passwordEncoder;

    public UserDetailsServiceImpl(SysUserMapper userMapper, SysUserRoleMapper userRoleMapper,
                                  SysRoleMapper roleMapper, SysOrgMapper orgMapper,
                                  PasswordEncoder passwordEncoder) {
        this.userMapper = userMapper;
        this.userRoleMapper = userRoleMapper;
        this.roleMapper = roleMapper;
        this.orgMapper = orgMapper;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public UserDetails loadUserByUsername(String username) {
        return toLoginUser(requireEnabledUser(username));
    }

    /** 登录入口：只有数据库 BCrypt 校验通过才返回 JWT 所需用户信息。 */
    public LoginUser authenticate(String username, String rawPassword) {
        SysUser user = requireEnabledUser(username);
        if (rawPassword == null || user.getPassword() == null
                || !passwordEncoder.matches(rawPassword, user.getPassword())) {
            throw invalidCredentials();
        }
        try {
            LocalDateTime now = LocalDateTime.now();
            userMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                    .eq(SysUser::getId, user.getId())
                    .set(SysUser::getLastLoginTime, now)
                    .set(SysUser::getLastActiveTime, now));
        } catch (Exception ignored) {
            // 登录时间仅用于展示与在线统计，写失败不阻断认证
        }
        return toLoginUser(user);
    }

    /** 管理员重置密码：编码后只更新 sys_user 的密码和更新时间。 */
    public void resetPassword(String username, String rawPassword) {
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, username));
        if (user == null || Integer.valueOf(1).equals(user.getDeleted())) {
            throw new UsernameNotFoundException("用户不存在：" + username);
        }
        String encoded = passwordEncoder.encode(rawPassword);
        int updated = userMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, user.getId())
                .set(SysUser::getPassword, encoded)
                .setSql("token_version = token_version + 1")
                .set(SysUser::getUpdateTime, LocalDateTime.now()));
        if (updated == 0) {
            throw new UsernameNotFoundException("用户不存在：" + username);
        }
    }

    /** 当前用户令牌版本，登录时写入 JWT。 */
    public int tokenVersion(Long userId) {
        if (userId == null) {
            return 0;
        }
        SysUser user = userMapper.selectById(userId);
        return user == null || user.getTokenVersion() == null ? 0 : user.getTokenVersion();
    }

    private SysUser requireEnabledUser(String username) {
        if (username == null || username.isBlank()) {
            throw invalidCredentials();
        }
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, username));
        if (user == null || user.getId() == null || Integer.valueOf(1).equals(user.getDeleted())
                || !ENABLED.equals(user.getStatus())) {
            throw invalidCredentials();
        }
        return user;
    }

    private LoginUser toLoginUser(SysUser user) {
        List<SysUserRole> links = userRoleMapper.selectList(new LambdaQueryWrapper<SysUserRole>()
                .eq(SysUserRole::getUserId, user.getId()));
        if (links == null || links.isEmpty() || links.stream().anyMatch(Objects::isNull)) {
            throw invalidCredentials();
        }

        List<Long> roleIds = links.stream()
                .map(SysUserRole::getRoleId)
                .distinct()
                .toList();
        if (roleIds.isEmpty() || roleIds.stream().anyMatch(Objects::isNull)) {
            throw invalidCredentials();
        }
        List<SysRole> roles = roleMapper.selectBatchIds(roleIds);
        Map<Long, SysRole> rolesById = new HashMap<>();
        if (roles != null) {
            for (SysRole role : roles) {
                if (role != null && role.getId() != null) {
                    rolesById.put(role.getId(), role);
                }
            }
        }

        RoleMapping selected = null;
        SysRole selectedRole = null;
        for (Long roleId : roleIds) {
            SysRole role = rolesById.get(roleId);
            RoleMapping mapping = role == null ? null : mappingFor(role.getRoleCode());
            if (mapping == null || Integer.valueOf(1).equals(role.getDeleted())
                    || !ENABLED.equals(role.getStatus())) {
                throw invalidCredentials();
            }
            if (selected == null || mapping.priority() < selected.priority()) {
                selected = mapping;
                selectedRole = role;
            }
        }
        if (selected == null || user.getOrgId() == null) {
            throw invalidCredentials();
        }

        // 平台级账号（org_id=0）不属于任何机构，不应因缺少 sys_org 记录而无法登录。
        long orgId = user.getOrgId();
        SysOrg org = orgId == 0L ? null : orgMapper.selectById(orgId);
        if (orgId != 0L && (org == null || Integer.valueOf(1).equals(org.getDeleted()) || !ENABLED.equals(org.getStatus()))) {
            throw invalidCredentials();
        }
        String orgName = org != null ? org.getName() : "黔能碳溯平台";
        return new LoginUser(user.getId(), user.getUsername(), user.getRealName(),
                selected.roleKey(), user.getOrgId(), orgName, selected.authority(),
                selectedRole.getDataScope());
    }

    private static RoleMapping mappingFor(String roleCode) {
        for (RoleMapping mapping : ROLE_MAPPINGS) {
            if (mapping.roleCode().equals(roleCode)) {
                return mapping;
            }
        }
        return null;
    }

    private static BadCredentialsException invalidCredentials() {
        return new BadCredentialsException("账号或密码错误");
    }

    private record RoleMapping(int priority, String roleCode, String roleKey, String authority) {
    }
}
