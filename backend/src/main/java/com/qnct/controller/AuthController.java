package com.qnct.controller;

import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.config.RateLimit;
import com.qnct.dto.LoginRequest;
import com.qnct.dto.LoginResponse;
import com.qnct.dto.UserInfoDto;
import com.qnct.security.JwtUtil;
import com.qnct.security.LoginUser;
import com.qnct.security.UserDetailsServiceImpl;
import com.qnct.service.BlacklistGuard;
import com.qnct.service.PermissionService;
import jakarta.validation.Valid;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 认证：登录/登出/当前用户。 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final UserDetailsServiceImpl users;
    private final JwtUtil jwtUtil;
    private final PermissionService permissions;
    private final BlacklistGuard blacklist;

    public AuthController(UserDetailsServiceImpl users, JwtUtil jwtUtil,
                          PermissionService permissions, BlacklistGuard blacklist) {
        this.users = users;
        this.jwtUtil = jwtUtil;
        this.permissions = permissions;
        this.blacklist = blacklist;
    }

    @RateLimit(requests = 10, seconds = 60, key = "login")
    @PostMapping("/login")
    public Result<LoginResponse> login(@Valid @RequestBody LoginRequest req) {
        LoginUser user;
        try {
            user = users.authenticate(req.username(), req.password());
        } catch (BadCredentialsException | UsernameNotFoundException e) {
            // 仅账号、账户状态或密码认证失败转 401；数据库等系统异常必须原样冒泡。
            throw new BizException(401, "账号或密码错误");
        }
        blacklist.checkLogin(user);
        Map<String, Object> claims = new HashMap<>();
        claims.put("realName", user.getRealName());
        claims.put("roleKey", user.getRoleKey());
        claims.put("orgId", user.getOrgId());
        claims.put("orgName", user.getOrgName());
        claims.put("authority", user.getAuthority());
        claims.put("dataScope", user.getDataScope());
        claims.put("tokenVersion", users.tokenVersion(user.getId()));
        String token = jwtUtil.issue(user.getId(), user.getUsername(), claims);
        PermissionService.UserPerms perms = permissions.userPerms(user.getId());
        UserInfoDto info = new UserInfoDto(user.getId(), user.getUsername(), user.getRealName(),
                user.getRoleKey(), user.getOrgId(), user.getOrgName(), user.getDataScope(),
                homePath(user.getRoleKey()), List.copyOf(perms.codes()), perms.menuPaths());
        return Result.ok(new LoginResponse(token, info));
    }

    private String homePath(String roleKey) {
        return switch (roleKey) {
            case "admin" -> "/admin/dashboard";
            case "gov" -> "/gov/dashboard";
            case "agency" -> "/agency/dashboard";
            case "national" -> "/national/issuance";
            default -> "/enterprise/dashboard";
        };
    }

    @PostMapping("/logout")
    public Result<Void> logout(@RequestHeader(value = "Authorization", required = false) String authorization) {
        if (authorization != null && authorization.startsWith("Bearer ")) {
            jwtUtil.revoke(authorization.substring(7));
        }
        return Result.ok();
    }
}
