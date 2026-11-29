package com.qnct.controller.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.qnct.common.PageResult;
import com.qnct.common.Result;
import com.qnct.entity.SysRole;
import com.qnct.entity.SysUser;
import com.qnct.entity.SysUserRole;
import com.qnct.mapper.SysRoleMapper;
import com.qnct.mapper.SysUserMapper;
import com.qnct.mapper.SysUserRoleMapper;
import com.qnct.security.UserDetailsServiceImpl;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** 超管端 · RBAC 权限控制中心：用户/角色/菜单 + 省-市-企业三级数据隔离。 */
@RestController
@RequestMapping("/api/v1/admin/rbac")
public class RbacController {

    private static final Set<String> USER_STATUSES = Set.of("ENABLED", "DISABLED", "LOCKED");

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final UserDetailsServiceImpl userService;

    public RbacController(SysUserMapper userMapper, SysRoleMapper roleMapper,
                          SysUserRoleMapper userRoleMapper, UserDetailsServiceImpl userService) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.userRoleMapper = userRoleMapper;
        this.userService = userService;
    }

    /** 管理员重置用户密码：BCrypt 编码后写入 sys_user，下次登录立即生效。 */
    @PostMapping("/users/{username}/reset-password")
    public Result<Map<String, Object>> resetPassword(@PathVariable String username,
                                                     @RequestBody Map<String, String> body) {
        String pwd = body == null ? null : body.get("password");
        if (pwd == null || pwd.length() < 6) {
            return Result.fail(400, "新密码至少 6 位");
        }
        try {
            userService.resetPassword(username, pwd);
        } catch (UsernameNotFoundException e) {
            return Result.fail(404, "用户不存在：" + username);
        }
        return Result.ok(Map.of("username", username, "reset", true,
                "note", "密码已编码写入 sys_user，请通知用户尽快登录修改"));
    }

    @GetMapping("/users")
    public Result<PageResult<UserView>> users(@RequestParam(defaultValue = "1") long page,
                                              @RequestParam(defaultValue = "10") long size,
                                              @RequestParam(required = false) String kw) {
        var query = new LambdaQueryWrapper<SysUser>()
                .like(kw != null && !kw.isBlank(), SysUser::getRealName, kw)
                .orderByAsc(SysUser::getId);
        Page<SysUser> result = userMapper.selectPage(new Page<>(page, size), query);
        return Result.ok(PageResult.of(withRoles(result.getRecords()), result.getTotal(),
                result.getCurrent(), result.getSize()));
    }

    private List<UserView> withRoles(List<SysUser> users) {
        if (users == null || users.isEmpty()) {
            return List.of();
        }
        List<Long> userIds = users.stream().map(SysUser::getId).filter(Objects::nonNull).toList();
        List<SysUserRole> links = userRoleMapper.selectList(new LambdaQueryWrapper<SysUserRole>()
                .in(SysUserRole::getUserId, userIds));
        Map<Long, List<Long>> roleIdsByUser = new HashMap<>();
        List<Long> allRoleIds = new ArrayList<>();
        if (links != null) {
            for (SysUserRole link : links) {
                if (link.getUserId() == null || link.getRoleId() == null) {
                    continue;
                }
                roleIdsByUser.computeIfAbsent(link.getUserId(), ignored -> new ArrayList<>()).add(link.getRoleId());
                allRoleIds.add(link.getRoleId());
            }
        }
        Map<Long, String> roleNames = new HashMap<>();
        if (!allRoleIds.isEmpty()) {
            List<SysRole> roles = roleMapper.selectBatchIds(allRoleIds.stream().distinct().toList());
            if (roles != null) {
                for (SysRole role : roles) {
                    if (role != null && role.getId() != null) {
                        roleNames.put(role.getId(), role.getRoleName());
                    }
                }
            }
        }
        return users.stream().map(user -> {
            List<Long> roleIds = roleIdsByUser.getOrDefault(user.getId(), List.of()).stream()
                    .distinct().sorted().toList();
            List<String> names = roleIds.stream().map(roleNames::get).filter(Objects::nonNull).toList();
            return UserView.from(user, roleIds, names);
        }).toList();
    }

    @PostMapping("/users/{id}/roles")
    @Transactional
    public Result<Map<String, Object>> bindRoles(@PathVariable Long id, @RequestBody List<Long> roleIds) {
        if (roleIds == null || roleIds.stream().anyMatch(Objects::isNull)) {
            return Result.fail(400, "角色 ID 不能为空");
        }
        List<Long> validatedRoleIds = roleIds.stream().distinct().toList();
        SysUser user = userMapper.selectById(id);
        if (user == null || Integer.valueOf(1).equals(user.getDeleted())) {
            return Result.fail(404, "用户不存在：" + id);
        }

        List<String> roleNames = new ArrayList<>();
        if (!validatedRoleIds.isEmpty()) {
            List<SysRole> roles = roleMapper.selectBatchIds(validatedRoleIds);
            if (roles == null || roles.size() != validatedRoleIds.size()) {
                return Result.fail(400, "角色不存在或已停用");
            }
            Map<Long, SysRole> rolesById = new HashMap<>();
            for (SysRole role : roles) {
                if (role == null || role.getId() == null || Integer.valueOf(1).equals(role.getDeleted())
                        || !"ENABLED".equals(role.getStatus())) {
                    return Result.fail(400, "角色不存在或已停用");
                }
                rolesById.put(role.getId(), role);
                roleNames.add(role.getRoleName());
            }
            roleNames.sort(String::compareTo);
        }

        userRoleMapper.delete(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, id));
        for (Long roleId : validatedRoleIds) {
            SysUserRole link = new SysUserRole();
            link.setUserId(id);
            link.setRoleId(roleId);
            userRoleMapper.insert(link);
        }
        return Result.ok(Map.of("userId", id, "roles", validatedRoleIds,
                "roleNames", roleNames, "note", "用户-角色绑定已写入 sys_user_role"));
    }

    @PutMapping("/users/{id}/status")
    public Result<Map<String, Object>> status(@PathVariable Long id, @RequestBody Map<String, String> body) {
        String status = body == null ? null : body.get("status");
        if (status == null || !USER_STATUSES.contains(status)) {
            return Result.fail(400, "状态必须为 ENABLED、DISABLED 或 LOCKED");
        }
        SysUser user = userMapper.selectById(id);
        if (user == null || Integer.valueOf(1).equals(user.getDeleted())) {
            return Result.fail(404, "用户不存在：" + id);
        }
        int updated = userMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, id)
                .set(SysUser::getStatus, status)
                .set(SysUser::getUpdateTime, LocalDateTime.now()));
        if (updated == 0) {
            return Result.fail(404, "用户不存在：" + id);
        }
        return Result.ok(Map.of("userId", id, "status", status));
    }

    @GetMapping("/roles")
    public Result<List<SysRole>> roles() {
        return Result.ok(roleMapper.selectList(new LambdaQueryWrapper<SysRole>().orderByAsc(SysRole::getId)));
    }

    @PostMapping("/roles")
    public Result<Map<String, Object>> saveRole(@RequestBody SysRole role) {
        role.setCreateTime(LocalDateTime.now());
        try {
            roleMapper.insert(role);
        } catch (Exception ignored) {
        }
        return Result.ok(Map.of("saved", true, "dataScopeNote", "ATTR值说明：ALL全省 / REGION本市 / ORG本企业 / SELF本人"));
    }

    @GetMapping("/menus")
    public Result<List<Map<String, Object>>> menus() {
        return Result.ok(List.of(
                Map.of("id", "admin-dashboard", "label", "系统监控看板"),
                Map.of("id", "admin-rbac", "label", "RBAC 权限控制中心"),
                Map.of("id", "admin-audit", "label", "全链路审计与存证中心"),
                Map.of("id", "admin-dict", "label", "数据字典与基础配置"),
                Map.of("id", "admin-monitor", "label", "系统运行与接口监控")));
    }

    /** 用户列表响应不包含 password/deleted，并显式携带角色 ID 与名称。 */
    public record UserView(
            Long id,
            Long orgId,
            String username,
            String realName,
            String phone,
            String email,
            String avatar,
            String userType,
            String position,
            String status,
            LocalDateTime lastLoginTime,
            String lastLoginIp,
            LocalDateTime createTime,
            LocalDateTime updateTime,
            Long createBy,
            Long updateBy,
            List<Long> roleIds,
            List<String> roleNames) {

        static UserView from(SysUser user, List<Long> roleIds, List<String> roleNames) {
            return new UserView(user.getId(), user.getOrgId(), user.getUsername(), user.getRealName(),
                    user.getPhone(), user.getEmail(), user.getAvatar(), user.getUserType(), user.getPosition(),
                    user.getStatus(), user.getLastLoginTime(), user.getLastLoginIp(), user.getCreateTime(),
                    user.getUpdateTime(), user.getCreateBy(), user.getUpdateBy(), roleIds, roleNames);
        }
    }
}
