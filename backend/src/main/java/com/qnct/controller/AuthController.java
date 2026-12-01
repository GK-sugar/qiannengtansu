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
import jakarta.validation.Valid;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

/** 认证：登录/登出/当前用户。 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final UserDetailsServiceImpl users;
    private final JwtUtil jwtUtil;

    public AuthController(UserDetailsServiceImpl users, JwtUtil jwtUtil) {
        this.users = users;
        this.jwtUtil = jwtUtil;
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
        Map<String, Object> claims = new HashMap<>();
        claims.put("realName", user.getRealName());
        claims.put("roleKey", user.getRoleKey());
        claims.put("orgId", user.getOrgId());
        claims.put("orgName", user.getOrgName());
        claims.put("authority", user.getAuthority());
        claims.put("dataScope", user.getDataScope());
        String token = jwtUtil.issue(user.getId(), user.getUsername(), claims);
        UserInfoDto info = new UserInfoDto(user.getId(), user.getUsername(), user.getRealName(),
                user.getRoleKey(), user.getOrgId(), user.getOrgName(), user.getDataScope(),
                homePath(user.getRoleKey()));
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

    @GetMapping("/me")
    public Result<UserInfoDto> me(Authentication auth) {
        if (auth == null || !(auth.getPrincipal() instanceof LoginUser user)) {
            return Result.fail(401, "未登录或Token已过期");
        }
        return Result.ok(new UserInfoDto(user.getId(), user.getUsername(), user.getRealName(),
                user.getRoleKey(), user.getOrgId(), user.getOrgName(), user.getDataScope(),
                homePath(user.getRoleKey())));
    }

    @PostMapping("/logout")
    public Result<Void> logout() {
        // 无状态 JWT：删除本地 Token 即登出；生产可加 Redis 黑名单。
        return Result.ok();
    }
}
