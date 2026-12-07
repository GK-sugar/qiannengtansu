package com.qnct.migration;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ISSUE-75 回归：Flyway 迁移版本号必须唯一。
 *
 * 重复版本只会在应用启动/迁移时抛出 "Found more than one migration with version x"；
 * 空库迁移测试（{@link FlywayMigrationCheckTest}）依赖 CI_MYSQL_URL 才执行，
 * 这里在普通单测阶段静态兜住，避免再次出现 V49 重号。
 */
class MigrationVersionUniqueTest {

    @Test
    void migrationVersionsAreUnique() throws Exception {
        Path dir = Path.of("src/main/resources/db/migration");
        Map<String, List<String>> byVersion = new LinkedHashMap<>();
        try (Stream<Path> files = Files.list(dir)) {
            files.map(path -> path.getFileName().toString())
                    .filter(name -> name.matches("^V\\d+__.*\\.(sql|java)$"))
                    .forEach(name -> {
                        String version = name.substring(1, name.indexOf("__"));
                        byVersion.computeIfAbsent(version, key -> new ArrayList<>()).add(name);
                    });
        }

        List<String> duplicates = new ArrayList<>();
        byVersion.forEach((version, names) -> {
            if (names.size() > 1) {
                duplicates.add("V" + version + " = " + names);
            }
        });

        assertTrue(duplicates.isEmpty(), "存在重复的 Flyway 迁移版本：" + duplicates);
        assertTrue(byVersion.size() > 40, "迁移文件扫描数量异常：" + byVersion.size());
    }
}
