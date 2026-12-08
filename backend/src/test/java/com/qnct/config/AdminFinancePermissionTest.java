package com.qnct.config;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ISSUE-76 回归：超管端绿色金融审批必须有菜单与接口权限，并授予 SUPER_ADMIN。
 */
class AdminFinancePermissionTest {

    @Test
    void migrationSeedsMenuApiAndSuperAdminGrant() throws Exception {
        String sql = Files.readString(
                Path.of("../backend/src/main/resources/db/migration/V52__admin_finance_permission.sql"));

        assertTrue(sql.contains("(507,5,'MENU','admin:finance'"), "菜单权限应挂在超管端 parent=5");
        assertTrue(sql.contains("'/admin/finance'"), "菜单路由必须与前端一致");
        assertTrue(sql.contains("(3506,507,'API','api:admin:finance'"), "接口权限应挂在新菜单下");
        assertTrue(sql.contains("'/api/v1/admin/finance/**'"), "接口路径应覆盖管理端金融全部接口");
        assertTrue(sql.contains("role_code = 'SUPER_ADMIN'"), "权限必须授予 SUPER_ADMIN");
        assertTrue(sql.contains("p.id IN (507, 3506)"), "菜单与接口权限必须同时授权");
    }
}
