package com.qnct.config;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ISSUE-47 / ISSUE-82 回归：README 数字与迁移版本必须与仓库实际文件一致。
 */
class ReadmeConsistencyTest {

    private static final Path REPO = Path.of("..");
    private static final Path README = REPO.resolve("README.md");

    @Test
    void readmeDoesNotCarryStaleCountsOrMigrationVersion() throws Exception {
        String readme = Files.readString(README);

        assertFalse(readme.contains("32 个测试类（134 用例）"));
        assertFalse(readme.contains("32 类 134 用例"));
        assertFalse(readme.contains("V1~V31"));
        assertFalse(readme.contains("70 张业务表"));
        assertFalse(readme.contains("V1→V31"));
        assertFalse(readme.contains("49 个控制器、172 个接口"));
        assertFalse(readme.contains("V1~V49"));
        assertFalse(readme.contains("V1→V49"));
        assertFalse(readme.contains("V1→V38"));
        assertFalse(readme.contains("65 张业务表"));
        assertFalse(readme.contains("46 个 SQL 脚本"));
        assertFalse(readme.contains("50 个控制器"));
        assertFalse(readme.contains("178 个接口"));
        assertFalse(readme.contains("81 个测试类"));
        assertFalse(readme.contains("Vitest 10 文件 27 用例"));
        assertFalse(readme.contains("views 下全部 50 个页面"));
        assertFalse(readme.contains("views 50 页"));
        assertFalse(readme.contains("五端 50 个页面"));
        assertFalse(readme.contains("V1→V50"));
        assertFalse(readme.contains("V1~V50"));
        assertFalse(readme.contains("V1→V51"));
        assertFalse(readme.contains("V1~V51"));
        assertFalse(readme.contains("V1→V52"));
        assertFalse(readme.contains("V1~V52"));
        assertFalse(readme.contains("V1→V53"));
        assertFalse(readme.contains("V1~V53"));
        assertFalse(readme.contains("V1→V54"));
        assertFalse(readme.contains("V1~V54"));
        assertFalse(readme.contains("V1→V55"));
        assertFalse(readme.contains("V1~V55"));
        assertFalse(readme.contains("qnct_full_20261205.sql"));
        assertTrue(readme.contains("V1→V56"));
        assertTrue(readme.contains("V1~V56"));
        assertTrue(readme.contains("qnct_full_20261209.sql"));
    }

    @Test
    void readmeCountsMatchRepository() throws Exception {
        String readme = Files.readString(README);

        Path migrationDir = REPO.resolve("backend/src/main/resources/db/migration");
        List<Path> sqlMigrations = list(migrationDir, ".sql");
        Pattern create = Pattern.compile("(?im)^\\s*CREATE\\s+TABLE\\b");
        Pattern drop = Pattern.compile("(?im)^\\s*DROP\\s+TABLE\\b");
        long created = 0;
        long dropped = 0;
        for (Path file : sqlMigrations) {
            String sql = Files.readString(file);
            created += count(create, sql);
            dropped += count(drop, sql);
        }
        long tables = created - dropped;

        List<Path> controllers = list(REPO.resolve("backend/src/main/java"), "Controller.java");
        Pattern mapping = Pattern.compile("@(Get|Post|Put|Delete|Patch)Mapping");
        long endpoints = 0;
        for (Path file : controllers) {
            endpoints += count(mapping, Files.readString(file));
        }

        List<Path> testClasses = list(REPO.resolve("backend/src/test/java"), "Test.java");
        Pattern testAnnotation = Pattern.compile("(?m)^\\s*@Test\\b");
        long testCases = 0;
        for (Path file : testClasses) {
            testCases += count(testAnnotation, Files.readString(file));
        }

        Path frontendSrc = REPO.resolve("frontend/src");
        long vueFiles = list(frontendSrc, ".vue").size();
        long viewPages = list(frontendSrc.resolve("views"), ".vue").size();
        List<Path> vitestFiles = list(frontendSrc, ".test.ts");
        Pattern vitestCase = Pattern.compile("(?m)^\\s*(it|test)(\\.each\\([^)]*\\))?\\s*\\(");
        long vitestCases = 0;
        for (Path file : vitestFiles) {
            vitestCases += count(vitestCase, Files.readString(file));
        }

        assertTrue(readme.contains(sqlMigrations.size() + " 个 SQL 脚本"), "README SQL 脚本数应与迁移目录一致");
        assertTrue(readme.contains(tables + " 张业务表"), "README 表数应按建表−删表净数");
        assertTrue(readme.contains("| 后端控制器 | " + controllers.size() + " 个 |"), "README 控制器数应与 controller 目录一致");
        assertTrue(readme.contains("| REST 接口 | " + endpoints + " 个 |"), "README 接口数应与 @*Mapping 合计一致");
        Path v56 = migrationDir.resolve("V56__restore_cbam_dict_and_config.sql");
        assertTrue(Files.exists(v56), "V56 迁移文件应存在");
        String v56Sql = Files.readString(v56);
        assertTrue(v56Sql.contains("CBAM_2033") && v56Sql.contains("cbam.eua.price"), "V56 应补齐 CBAM 年度字典与 EUA 配置");
        assertFalse(v56Sql.toUpperCase().contains("DELETE"), "V56 只做幂等补数，不得删除既有数据");

        assertTrue(readme.contains("后端 " + testClasses.size() + " 个测试类（" + testCases + " 个 @Test"), "README 后端测试类数与 @Test 数应与测试源码一致");
        assertTrue(readme.contains("src 下共 " + vueFiles + " 个"), "README .vue 文件数应与 frontend/src 一致");
        assertTrue(readme.contains("views 页面 " + viewPages + " 个"), "README views 页面数应与 frontend/src/views 一致");
        assertTrue(readme.contains("前端 Vitest " + vitestFiles.size() + " 文件 " + vitestCases + " 用例"), "README Vitest 数应与前端测试文件一致");
    }

    private static List<Path> list(Path root, String suffix) throws IOException {
        try (Stream<Path> stream = Files.walk(root)) {
            return stream.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(suffix))
                    .toList();
        }
    }

    private static long count(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        long count = 0;
        while (matcher.find()) {
            count++;
        }
        return count;
    }
}
