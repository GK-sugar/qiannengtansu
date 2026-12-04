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
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * JWT 认证过滤器：Authorization: Bearer <token>
 */
@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;
    private final PermissionService permissions;

    public JwtAuthFilter(JwtUtil jwtUtil, PermissionService permissions) {
        this.jwtUtil = jwtUtil;
        this.permissions = permissions;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String header = req.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7);
            if (jwtUtil.valid(token)) {
                Claims c = jwtUtil.parse(token);
                LoginUser user = new LoginUser(
                        Long.valueOf(c.getId()),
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
}