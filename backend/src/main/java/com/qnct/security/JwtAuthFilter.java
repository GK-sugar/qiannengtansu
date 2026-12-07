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
import java.util.concurrent.ConcurrentHashMap;

/**
 * JWT 认证过滤器：Authorization: Bearer <token>
 */
@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;
    private final PermissionService permissions;
    private final JdbcTemplate jdbc;
    /** 活跃时间刷新节流：同一用户每分钟最多写一次库 */
    private static final Map<Long, Long> LAST_TOUCH = new ConcurrentHashMap<>();
    private static final long TOUCH_INTERVAL_MS = 60_000L;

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
                touchActive(userId);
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

    /** 记录最近活跃时间，供管理端在线会话统计；写库失败不影响请求。 */
    private void touchActive(Long userId) {
        if (userId == null) return;
        long now = System.currentTimeMillis();
        Long previous = LAST_TOUCH.get(userId);
        if (previous != null && now - previous < TOUCH_INTERVAL_MS) return;
        LAST_TOUCH.put(userId, now);
        if (LAST_TOUCH.size() > 10_000) {
            LAST_TOUCH.entrySet().removeIf(e -> now - e.getValue() > TOUCH_INTERVAL_MS * 10);
        }
        try {
            jdbc.update("UPDATE sys_user SET last_active_time=NOW() WHERE id=? AND deleted=0", userId);
        } catch (Exception ignored) {
            // 在线统计非关键路径，数据库抖动时不影响认证
        }
    }

    private void unauthorized(HttpServletResponse res, String msg) throws IOException {
        res.setStatus(401);
        res.setContentType("application/json;charset=UTF-8");
        res.getWriter().write("{\"code\":401,\"msg\":\"" + msg + "\",\"data\":null}");
    }
}