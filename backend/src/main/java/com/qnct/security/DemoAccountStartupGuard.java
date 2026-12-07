package com.qnct.security;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.qnct.entity.SysUser;
import com.qnct.mapper.SysUserMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 生产启动守卫：V3 会向任何新库种入 5 端演示账号，密码在 README/登录页公开。
 * prod profile 下若这些账号仍启用且口令仍是公开默认值，自动禁用并告警，
 * 既保证首次部署能启动，也不让生产带着公开后门运行。
 */
@Component
@Profile("prod")
public class DemoAccountStartupGuard implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoAccountStartupGuard.class);

    private static final Map<String, String> PUBLISHED_DEFAULTS = new LinkedHashMap<>();

    static {
        PUBLISHED_DEFAULTS.put("enterprise", "ent888");
        PUBLISHED_DEFAULTS.put("gov", "gov888");
        PUBLISHED_DEFAULTS.put("agency", "agency888");
        PUBLISHED_DEFAULTS.put("national", "nat888");
        PUBLISHED_DEFAULTS.put("superadmin", "admin888");
    }

    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.bootstrap.admin-password:}")
    private String bootstrapPassword;

    public DemoAccountStartupGuard(SysUserMapper userMapper, PasswordEncoder passwordEncoder) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void run(ApplicationArguments args) {
        List<SysUser> users = userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                .in(SysUser::getUsername, PUBLISHED_DEFAULTS.keySet())
                .eq(SysUser::getStatus, "ENABLED"));
        List<String> disabled = new ArrayList<>();
        String bootstrap = bootstrapPassword == null ? "" : bootstrapPassword.trim();
        if (users != null) {
            for (SysUser user : users) {
                if (Integer.valueOf(1).equals(user.getDeleted())) continue;
                String defaultPassword = PUBLISHED_DEFAULTS.get(user.getUsername());
                if (defaultPassword == null || user.getPassword() == null
                        || !passwordEncoder.matches(defaultPassword, user.getPassword())) {
                    continue;
                }
                // 首启引导：superadmin 通过环境变量注入强密码时不禁用，直接改密
                if ("superadmin".equals(user.getUsername()) && !bootstrap.isEmpty()) {
                    if (bootstrap.length() < 12 || PUBLISHED_DEFAULTS.containsValue(bootstrap)) {
                        log.warn("APP_BOOTSTRAP_ADMIN_PASSWORD 强度不足（需 ≥12 位且不能是公开默认口令），"
                                + "superadmin 将继续被禁用");
                    } else {
                        int updated = userMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                                .eq(SysUser::getId, user.getId())
                                .eq(SysUser::getStatus, "ENABLED")
                                .set(SysUser::getPassword, passwordEncoder.encode(bootstrap))
                                .setSql("token_version = token_version + 1")
                                .set(SysUser::getUpdateTime, LocalDateTime.now()));
                        if (updated == 0) {
                            throw new IllegalStateException(
                                    "Unable to initialize bootstrap superadmin password");
                        }
                        log.info("Production superadmin password initialized from APP_BOOTSTRAP_ADMIN_PASSWORD");
                        continue;
                    }
                }
                int updated = userMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                        .eq(SysUser::getId, user.getId())
                        .eq(SysUser::getStatus, "ENABLED")
                        .set(SysUser::getStatus, "DISABLED")
                        .set(SysUser::getUpdateTime, LocalDateTime.now()));
                if (updated == 0) {
                    throw new IllegalStateException("Unable to disable demo account with default password: "
                            + user.getUsername());
                }
                disabled.add(user.getUsername());
            }
        }
        if (!disabled.isEmpty()) {
            log.warn("Production startup disabled {} demo accounts still using published default passwords: {}",
                    disabled.size(), String.join(", ", disabled));
        } else {
            log.info("Production demo-account guard passed: no published default passwords are active");
        }
    }
}
