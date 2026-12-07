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
import org.springframework.security.crypto.password.PasswordEncoder;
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
    private static final Set<String> USER_TYPES = Set.of("ADMIN", "GOV", "AGENCY", "ENTERPRISE");

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final UserDetailsServiceImpl userService;
    private final JdbcTemplate jdbc;
    private final PermissionService permissionService;
    private final PasswordEncoder passwordEncoder;

    public RbacController(SysUserMapper userMapper, SysRoleMapper roleMapper,
                          SysUserRoleMapper userRoleMapper, UserDetailsServiceImpl userService,
                          JdbcTemplate jdbc, PermissionService permissionService,
                          PasswordEncoder passwordEncoder) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.userRoleMapper = userRoleMapper;
        this.userService = userService;
        this.jdbc = jdbc;
        this.permissionService = permissionService;
        this.passwordEncoder = passwordEncoder;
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

    /** 新增用户：BCrypt 初始密码 + 角色绑定；用户名唯一 */
    @PostMapping("/users")
    @Transactional
    public Result<Map<String, Object>> createUser(@RequestBody Map<String, Object> body) {
        String username = str(body.get("username"));
        String password = str(body.get("password"));
        String realName = str(body.get("realName"));
        if (!username.matches("[A-Za-z0-9_.-]{3,64}")) {
            return Result.fail(400, "用户名 3-64 位，仅允许字母/数字/._-");
        }
        if (password.length() < 6) {
            return Result.fail(400, "初始密码至少 6 位");
        }
        if (realName.isBlank()) {
            return Result.fail(400, "姓名 realName 必填");
        }
        Long orgId = asLong(body.get("orgId"));
        if (orgId == null || count("SELECT COUNT(*) FROM sys_org WHERE id=? AND deleted=0", orgId) == 0) {
            return Result.fail(400, "所属组织不存在");
        }
        String userType = str(body.get("userType")).toUpperCase();
        if (!USER_TYPES.contains(userType)) {
            return Result.fail(400, "用户类型必须是 " + USER_TYPES);
        }
        List<Long> roleIds = asLongList(body.get("roleIds"));
        if (roleIds.isEmpty()) {
            return Result.fail(400, "至少绑定一个角色");
        }
        String placeholders = String.join(",", roleIds.stream().map(ignored -> "?").toList());
        Long roleCount = jdbc.queryForObject("SELECT COUNT(*) FROM sys_role WHERE deleted=0 "
                + "AND status='ENABLED' AND id IN (" + placeholders + ")", Long.class, roleIds.toArray());
        if (roleCount == null || roleCount.longValue() != roleIds.size()) {
            return Result.fail(400, "存在无效或停用的角色");
        }
        SysUser user = new SysUser();
        user.setOrgId(orgId);
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(password));
        user.setRealName(realName);
        user.setPhone(str(body.get("phone")));
        user.setEmail(str(body.get("email")));
        user.setPosition(str(body.get("position")));
        user.setUserType(userType);
        user.setStatus("ENABLED");
        user.setTokenVersion(0);
        user.setCreateTime(LocalDateTime.now());
        user.setUpdateTime(LocalDateTime.now());
        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException e) {
            return Result.fail(409, "用户名已存在：" + username);
        }
        for (Long roleId : roleIds) {
            SysUserRole link = new SysUserRole();
            link.setUserId(user.getId());
            link.setRoleId(roleId);
            userRoleMapper.insert(link);
        }
        return Result.ok(Map.of("saved", true, "userId", user.getId(), "username", username));
    }

    /** 编辑用户资料：用户名不可改；密码可选重置（递增 token_version 使旧 Token 失效） */
    @PutMapping("/users/{id}")
    @Transactional
    public Result<Map<String, Object>> updateUser(@PathVariable Long id,
                                                  @RequestBody Map<String, Object> body) {
        SysUser user = userMapper.selectById(id);
        if (user == null || Integer.valueOf(1).equals(user.getDeleted())) {
            return Result.fail(404, "用户不存在：" + id);
        }
        LambdaUpdateWrapper<SysUser> update = new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, id)
                .set(SysUser::getUpdateTime, LocalDateTime.now());
        if (body.get("realName") != null) {
            String realName = str(body.get("realName"));
            if (realName.isBlank()) return Result.fail(400, "姓名不能为空");
            update.set(SysUser::getRealName, realName);
        }
        if (body.get("phone") != null) update.set(SysUser::getPhone, str(body.get("phone")));
        if (body.get("email") != null) update.set(SysUser::getEmail, str(body.get("email")));
        if (body.get("position") != null) update.set(SysUser::getPosition, str(body.get("position")));
        if (body.get("userType") != null) {
            String userType = str(body.get("userType")).toUpperCase();
            if (!USER_TYPES.contains(userType)) return Result.fail(400, "用户类型必须是 " + USER_TYPES);
            update.set(SysUser::getUserType, userType);
        }
        if (body.get("orgId") != null) {
            Long orgId = asLong(body.get("orgId"));
            if (orgId == null || count("SELECT COUNT(*) FROM sys_org WHERE id=? AND deleted=0", orgId) == 0) {
                return Result.fail(400, "所属组织不存在");
            }
            update.set(SysUser::getOrgId, orgId);
        }
        if (body.get("password") != null) {
            String password = str(body.get("password"));
            if (password.length() < 6) return Result.fail(400, "新密码至少 6 位");
            update.set(SysUser::getPassword, passwordEncoder.encode(password))
                    .setSql("token_version = token_version + 1");
        }
        userMapper.update(null, update);
        return Result.ok(Map.of("saved", true, "userId", id));
    }

    /** 角色启停：超管角色固定启用 */
    @PutMapping("/roles/{id}/status")
    public Result<Map<String, Object>> roleStatus(@PathVariable Long id,
                                                  @RequestBody Map<String, String> body) {
        SysRole role = roleMapper.selectById(id);
        if (role == null || Integer.valueOf(1).equals(role.getDeleted())) {
            return Result.fail(404, "角色不存在：" + id);
        }
        if ("SUPER_ADMIN".equals(role.getRoleCode())) {
            return Result.fail(400, "超管角色固定启用，不允许停用");
        }
        String status = body == null ? null : body.get("status");
        if (!"ENABLED".equals(status) && !"DISABLED".equals(status)) {
            return Result.fail(400, "状态只能是 ENABLED 或 DISABLED");
        }
        roleMapper.update(null, new LambdaUpdateWrapper<SysRole>()
                .eq(SysRole::getId, id)
                .set(SysRole::getStatus, status)
                .set(SysRole::getUpdateTime, LocalDateTime.now()));
        permissionService.clearAll();
        return Result.ok(Map.of("roleId", id, "status", status));
    }

    private long count(String sql, Object arg) {
        Long n = jdbc.queryForObject(sql, Long.class, arg);
        return n == null ? 0 : n;
    }

    private static String str(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    private static Long asLong(Object value) {
        if (value instanceof Number n) return n.longValue();
        if (value == null) return null;
        try {
            return Long.valueOf(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static List<Long> asLongList(Object value) {
        if (!(value instanceof List<?> list)) return List.of();
        return list.stream().map(RbacController::asLong).filter(Objects::nonNull).distinct().toList();
    }

    @GetMapping("/users")
    public Result<PageResult<UserView>> users(@RequestParam(defaultValue = "1") long page,
                                              @RequestParam(defaultValue = "10") long size,
                                              @RequestParam(required = false) String kw) {
        if (page < 1) throw new BizException(400, "page 必须大于等于 1");
        if (size < 1) throw new BizException(400, "size 必须大于等于 1");
        if (size > 100) throw new BizException(400, "size 不能超过 100");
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
    public Result<List<Map<String, Object>>> roles() {
        List<SysRole> list = roleMapper.selectList(new LambdaQueryWrapper<SysRole>().orderByAsc(SysRole::getId));
        Map<Long, Long> userCounts = new HashMap<>();
        for (Map<String, Object> row : jdbc.queryForList(
                "SELECT ur.role_id, COUNT(*) AS c FROM sys_user_role ur "
                        + "JOIN sys_user u ON u.id=ur.user_id AND u.deleted=0 GROUP BY ur.role_id")) {
            userCounts.put(((Number) row.get("role_id")).longValue(), ((Number) row.get("c")).longValue());
        }
        Map<Long, Long> permCounts = new HashMap<>();
        for (Map<String, Object> row : jdbc.queryForList(
                "SELECT role_id, COUNT(*) AS c FROM sys_role_permission GROUP BY role_id")) {
            permCounts.put(((Number) row.get("role_id")).longValue(), ((Number) row.get("c")).longValue());
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (SysRole role : list) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", role.getId());
            m.put("roleCode", role.getRoleCode());
            m.put("roleName", role.getRoleName());
            m.put("roleType", role.getRoleType());
            m.put("dataScope", role.getDataScope());
            m.put("remark", role.getRemark());
            m.put("status", role.getStatus());
            m.put("userCount", userCounts.getOrDefault(role.getId(), 0L));
            m.put("permCount", permCounts.getOrDefault(role.getId(), 0L));
            out.add(m);
        }
        return Result.ok(out);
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
