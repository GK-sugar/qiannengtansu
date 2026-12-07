package com.qnct.config;

import com.qnct.audit.AuditLogFilter;
import com.qnct.security.JwtAuthFilter;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Spring Security 配置：JWT 无状态 + 按四端角色做 URL 级隔离。
 * 数据隔离（省/市/企业三级）由 {@link RbacInterceptor} 注入 DataScopeContext，
 * 业务层通过 SecurityUtils.current() + DataScopeContext.get() 双重校验。
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;
    private final APIKeyAuthFilter apiKeyAuthFilter;
    private final AuditLogFilter auditLogFilter;

    public SecurityConfig(JwtAuthFilter jwtAuthFilter, APIKeyAuthFilter apiKeyAuthFilter,
                          AuditLogFilter auditLogFilter) {
        this.jwtAuthFilter = jwtAuthFilter;
        this.apiKeyAuthFilter = apiKeyAuthFilter;
        this.auditLogFilter = auditLogFilter;
    }

    /**
     * AuditLogFilter 只挂在 SecurityFilterChain 上（授权之后），
     * 禁止 Spring Boot 再按普通 Servlet Filter 自动注册，避免重复执行。
     */
    @Bean
    public FilterRegistrationBean<AuditLogFilter> auditLogFilterRegistration(AuditLogFilter filter) {
        FilterRegistrationBean<AuditLogFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http.csrf(csrf -> csrf.disable())
            .cors(cors -> {})
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                // SSE/异步 dispatch 不再二次鉴权，否则流式响应中途 Access Denied 被截断
                .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ASYNC).permitAll()
                .requestMatchers(
                        "/api/v1/auth/login",      // 仅登录公开；/auth/me、/logout 必须鉴权
                        "/api/v1/auth/register/**", // 企业/核查机构注册申请与进度查询（免登录）
                        "/api/v1/public/**",        // 扫码验真（免登录）
                        "/actuator/health",
                        "/error"
                ).permitAll()
                // 开放 API 由 APIKeyAuthFilter 鉴权（不依赖 JWT，放行后 Filter 内部验证）
                .requestMatchers("/api/v1/open/**").permitAll()
                // 字典全量只允许已登录角色读取（前端登录后动态加载）
                .requestMatchers("/api/v1/admin/dict/allItems").authenticated()
                // /actuator/health 公开；prometheus 仅经 nginx 内网白名单反代后放开，
                // 其余（metrics、info、beans、env、configprops、mappings、threaddump）仅 admin 可访问
                .requestMatchers("/actuator/health").permitAll()
                .requestMatchers("/actuator/prometheus").permitAll()
                .requestMatchers("/actuator/**").hasAuthority("ROLE_SUPER_ADMIN")
                .requestMatchers("/api/v1/admin/**").hasAuthority("ROLE_SUPER_ADMIN")
                .requestMatchers("/api/v1/gov/**").hasAnyAuthority("ROLE_GOV", "ROLE_SUPER_ADMIN")
                .requestMatchers("/api/v1/agency/**").hasAnyAuthority("ROLE_AGENCY", "ROLE_SUPER_ADMIN")
                // 企业端、国家级：admin（ROLE_SUPER_ADMIN）可以跨端访问做运维排查
                .requestMatchers("/api/v1/enterprise/**").hasAnyAuthority("ROLE_ENTERPRISE", "ROLE_SUPER_ADMIN")
                .requestMatchers("/api/v1/national/**").hasAnyAuthority("ROLE_NATIONAL", "ROLE_SUPER_ADMIN")
                .anyRequest().authenticated())
            .exceptionHandling(eh -> eh
                .authenticationEntryPoint((req, res, e) -> {
                    res.setStatus(401);
                    res.setContentType("application/json;charset=UTF-8");
                    res.getWriter().write("{\"code\":401,\"msg\":\"未登录或Token已过期\",\"data\":null}");
                })
                .accessDeniedHandler((req, res, e) -> {
                    res.setStatus(403);
                    res.setContentType("application/json;charset=UTF-8");
                    res.getWriter().write("{\"code\":403,\"msg\":\"无权访问\",\"data\":null}");
                }))
            // 安全响应头兜底（nginx 已配 HSTS/CSP，这里保留最关键几个防止绕过 nginx 直连）
            .headers(h -> h
                .contentSecurityPolicy(csp -> csp
                    .policyDirectives("default-src 'self'; script-src 'self' https://webapi.amap.com https://*.amap.com; style-src 'self' 'unsafe-inline'; img-src 'self' data: https:; connect-src 'self' https: wss:; font-src 'self' data:; frame-ancestors 'self'; base-uri 'self'; form-action 'self'"))
                .httpStrictTransportSecurity(hsts -> hsts.maxAgeInSeconds(31536000).includeSubDomains(true).preload(true))
                .frameOptions(fo -> fo.sameOrigin())
                .contentTypeOptions()
            )
            // Filter 顺序：APIKeyAuthFilter(仅 /open/**) → JwtAuthFilter(其余所有) → UsernamePasswordAuthenticationFilter
            .addFilterBefore(apiKeyAuthFilter, UsernamePasswordAuthenticationFilter.class)
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
            // 审计过滤器放在授权之后：未通过 URL 授权的请求不会触发快照查询
            .addFilterAfter(auditLogFilter, AuthorizationFilter.class);
        return http.build();
    }

    /** 密码编码：正式对接 sys_user 时启用 BCrypt */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}