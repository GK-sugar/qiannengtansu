package com.qnct.controller.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.qnct.common.BizException;
import com.qnct.common.PageResult;
import com.qnct.common.Result;
import com.qnct.entity.SysRole;
import com.qnct.entity.SysUser;
import com.qnct.entity.SysUserRole;
import com.qnct.mapper.SysRoleMapper;
import com.qnct.mapper.SysUserMapper;
import com.qnct.mapper.SysUserRoleMapper;
import com.qnct.security.UserDetailsServiceImpl;
import com.qnct.service.PermissionService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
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
    private final JdbcTemplate jdbc;
    private final PermissionService permissionService;

    public RbacController(SysUserMapper userMapper, SysRoleMapper roleMapper,
                          SysUserRoleMapper userRoleMapper, UserDetailsServiceImpl userService,
                          JdbcTemplate jdbc, PermissionService permissionService) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.userRoleMapper = userRoleMapper;
        this.userService = userService;
        this.jdbc = jdbc;
        this.permissionService = permissionService;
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
        permissionService.clearAll();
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
                .setSql("token_version = token_version + 1")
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
    @Transactional
    public Result<Map<String, Object>> saveRole(@RequestBody SysRole role) {
        role.setCreateTime(LocalDateTime.now());
        try {
            roleMapper.insert(role);
            if (role.getId() != null) {
                // 新角色默认获得共享接口权限，菜单/业务接口由管理员在权限树中勾选
                jdbc.update("INSERT IGNORE INTO sys_role_permission (role_id, permission_id) "
                        + "SELECT ?, id FROM sys_permission WHERE id IN (3001,3002,3003,3004,3005,3006)", role.getId());
            }
            permissionService.clearAll();
        } catch (DuplicateKeyException e) {
            throw new BizException(409, "角色码已存在，请更换后重试");
        }
        return Result.ok(Map.of("saved", true, "dataScopeNote", "ATTR值说明：ALL全省 / REGION本市 / ORG本企业 / SELF本人"));
    }

    /** 权限树（菜单/按钮/接口） */
    @GetMapping("/permissions")
    public Result<List<Map<String, Object>>> permissions() {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map<String, Object> r : jdbc.queryForList(
                "SELECT id, parent_id, perm_type, perm_code, perm_name, route_path, status "
                        + "FROM sys_permission WHERE deleted = 0 ORDER BY parent_id, sort, id")) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.get("id"));
            m.put("parentId", r.get("parent_id"));
            m.put("permType", r.get("perm_type"));
            m.put("permCode", r.get("perm_code"));
            m.put("permName", r.get("perm_name"));
            m.put("routePath", r.get("route_path"));
            m.put("status", r.get("status"));
            rows.add(m);
        }
        return Result.ok(rows);
    }

    @GetMapping("/roles/{id}/permissions")
    public Result<List<Long>> rolePermissions(@PathVariable Long id) {
        SysRole role = roleMapper.selectById(id);
        if (role == null || Integer.valueOf(1).equals(role.getDeleted())) {
            return Result.fail(404, "角色不存在：" + id);
        }
        return Result.ok(jdbc.queryForList(
                "SELECT permission_id FROM sys_role_permission WHERE role_id = ? ORDER BY permission_id",
                Long.class, id));
    }

    /** 保存角色权限（菜单/按钮/接口一次性覆盖） */
    @PostMapping("/roles/{id}/permissions")
    @Transactional
    public Result<Map<String, Object>> saveRolePermissions(@PathVariable Long id,
                                                           @RequestBody(required = false) List<Long> permissionIds) {
        SysRole role = roleMapper.selectById(id);
        if (role == null || Integer.valueOf(1).equals(role.getDeleted())) {
            return Result.fail(404, "角色不存在：" + id);
        }
        if ("SUPER_ADMIN".equals(role.getRoleCode())) {
            return Result.fail(400, "超管角色固定拥有全部权限，不允许修改");
        }
        List<Long> ids = permissionIds == null ? List.of() : permissionIds.stream()
                .filter(Objects::nonNull).distinct().toList();
        if (!ids.isEmpty()) {
            String placeholders = String.join(",", ids.stream().map(ignored -> "?").toList());
            Long exists = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM sys_permission WHERE deleted = 0 AND status = 'ENABLED' AND id IN ("
                            + placeholders + ")", Long.class, ids.toArray());
            if (exists == null || exists.longValue() != ids.size()) {
                return Result.fail(400, "存在无效或停用的权限项");
            }
        }
        jdbc.update("DELETE FROM sys_role_permission WHERE role_id = ?", id);
        for (Long permissionId : ids) {
            jdbc.update("INSERT INTO sys_role_permission (role_id, permission_id) VALUES (?,?)", id, permissionId);
        }
        permissionService.clearAll();
        return Result.ok(Map.of("roleId", id, "permissionCount", ids.size(), "saved", true));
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
