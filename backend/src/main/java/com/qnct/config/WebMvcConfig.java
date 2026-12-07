package com.qnct.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Spring MVC 注册：数据范围拦截器 + 其他 Web 层定制。
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final RbacInterceptor rbacInterceptor;
    private final PermissionInterceptor permissionInterceptor;
    private final BlacklistInterceptor blacklistInterceptor;

    public WebMvcConfig(RbacInterceptor rbacInterceptor, PermissionInterceptor permissionInterceptor,
                        BlacklistInterceptor blacklistInterceptor) {
        this.rbacInterceptor = rbacInterceptor;
        this.permissionInterceptor = permissionInterceptor;
        this.blacklistInterceptor = blacklistInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 数据范围拦截器：在 Security 过滤器之后（已拿到 LoginUser）、Handler 之前执行
        registry.addInterceptor(rbacInterceptor)
                .addPathPatterns("/api/**")
                // 公开接口不需要（没有 LoginUser）
                .excludePathPatterns(
                        "/api/v1/auth/login",
                        "/api/v1/auth/register/**",
                        "/api/v1/public/**",
                        "/error",
                        "/actuator/**"
                );
        // 黑名单冻结：企业非只读请求直接拒绝（登录在 AuthController 校验）
        registry.addInterceptor(blacklistInterceptor)
                .addPathPatterns("/api/**")
                .excludePathPatterns(
                        "/api/v1/auth/**",
                        "/api/v1/public/**",
                        "/api/v1/open/**",
                        "/error",
                        "/actuator/**"
                );
        // 接口级权限：未配置 API 权限的接口继续走 URL 角色规则
        registry.addInterceptor(permissionInterceptor)
                .addPathPatterns("/api/**")
                .excludePathPatterns(
                        "/api/v1/auth/login",
                        "/api/v1/auth/register/**",
                        "/api/v1/public/**",
                        "/api/v1/open/**",
                        "/api/v1/admin/dict/allItems",
                        "/error",
                        "/actuator/**"
                );
    }
}
