package com.qnct.security;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.qnct.entity.SysUser;
import com.qnct.mapper.SysUserMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 生产启动守卫：V3 会向任何新库种入 5 端演示账号，密码在 README/登录页公开。
 * prod profile 下若这些账号仍启用且口令仍是公开默认值，直接拒绝启动，
 * 避免生产环境带着公开后门运行。上线前改密（BCrypt）或禁用账号即可通过。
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

    public DemoAccountStartupGuard(SysUserMapper userMapper, PasswordEncoder passwordEncoder) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<SysUser> users = userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                .in(SysUser::getUsername, PUBLISHED_DEFAULTS.keySet())
                .eq(SysUser::getStatus, "ENABLED"));
        List<String> hits = new ArrayList<>();
        if (users != null) {
            for (SysUser user : users) {
                if (Integer.valueOf(1).equals(user.getDeleted())) continue;
                String defaultPassword = PUBLISHED_DEFAULTS.get(user.getUsername());
                if (defaultPassword != null && user.getPassword() != null
                        && passwordEncoder.matches(defaultPassword, user.getPassword())) {
                    hits.add(user.getUsername());
                }
            }
        }
        if (!hits.isEmpty()) {
            throw new IllegalStateException("Refusing to start with prod profile: demo accounts still use published "
                    + "default passwords: " + String.join(", ", hits)
                    + ". Change their BCrypt passwords or disable them before production startup.");
        }
        log.info("Production demo-account guard passed: no published default passwords are active");
    }
}
