package com.qnct.security;

import com.qnct.service.PermissionService;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * JWT 认证过滤器：Authorization: Bearer <token>
 */
@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;
    private final PermissionService permissions;
    private final JdbcTemplate jdbc;

    public JwtAuthFilter(JwtUtil jwtUtil, PermissionService permissions, JdbcTemplate jdbc) {
        this.jwtUtil = jwtUtil;
        this.permissions = permissions;
        this.jdbc = jdbc;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String header = req.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7);
            if (jwtUtil.valid(token)) {
                Claims c = jwtUtil.parse(token);
                Long userId = Long.valueOf(c.getId());
                if (!currentTokenValid(userId, c.get("tokenVersion"))) {
                    unauthorized(res, "登录状态已失效，请重新登录");
                    return;
                }
                LoginUser user = new LoginUser(
                        userId,
                        c.getSubject(),
                        c.get("realName", String.class),
                        c.get("roleKey", String.class),
                        c.get("orgId", Long.class),
                        c.get("orgName", String.class),
                        c.get("authority", String.class),
                        c.get("dataScope", String.class));
                List<GrantedAuthority> authorities = new ArrayList<>(user.getAuthorities());
                for (String code : permissions.userPerms(user.getId()).codes()) {
                    authorities.add(new SimpleGrantedAuthority("PERM_" + code));
                }
                UsernamePasswordAuthenticationToken auth =
                        new UsernamePasswordAuthenticationToken(user, null, authorities);
                auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(req));
                SecurityContextHolder.getContext().setAuthentication(auth);
            }
        }
        chain.doFilter(req, res);
    }

    /** 每次请求比对用户状态与 token_version：改密/停用/锁定后旧 token 立即失效。 */
    private boolean currentTokenValid(Long userId, Object tokenVersionClaim) {
        if (userId == null) {
            return false;
        }
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT status, token_version FROM sys_user WHERE id=? AND deleted=0", userId);
            if (rows.isEmpty() || !"ENABLED".equals(String.valueOf(rows.get(0).get("status")))) {
                return false;
            }
            Object dbVersion = rows.get(0).get("token_version");
            int tokenVersion = tokenVersionClaim instanceof Number number ? number.intValue() : 0;
            int currentVersion = dbVersion instanceof Number number ? number.intValue() : 0;
            return tokenVersion == currentVersion;
        } catch (Exception e) {
            return false;
        }
    }

    private void unauthorized(HttpServletResponse res, String msg) throws IOException {
        res.setStatus(401);
        res.setContentType("application/json;charset=UTF-8");
        res.getWriter().write("{\"code\":401,\"msg\":\"" + msg + "\",\"data\":null}");
    }
}