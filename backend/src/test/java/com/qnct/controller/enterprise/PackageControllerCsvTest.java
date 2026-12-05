package com.qnct.controller.enterprise;

import com.qnct.entity.EntActivityData;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ISSUE-04 回归：出海数据包 CSV 公式注入防护。
 */
class PackageControllerCsvTest {

    private final PackageController controller = new PackageController(null, null, null, null);

    private String buildCsv(String orgName, String period, String standard, List<EntActivityData> rows)
            throws Exception {
        Method method = PackageController.class.getDeclaredMethod(
                "buildCsv", String.class, String.class, String.class, List.class);
        method.setAccessible(true);
        return (String) method.invoke(controller, orgName, period, standard, rows);
    }

    private static EntActivityData row(String activityName, String unit, String dataSource) {
        EntActivityData row = new EntActivityData();
        row.setScope("1");
        row.setActivityName(activityName);
        row.setQuantity(new BigDecimal("1.000000"));
        row.setUnit(unit);
        row.setFactorValue(new BigDecimal("1.000000"));
        row.setGwp(BigDecimal.ONE);
        row.setEmissionCo2e(new BigDecimal("1.000000"));
        row.setDataSource(dataSource);
        return row;
    }

    @Test
    void prefixesFormulaTriggersInEveryTextCell() throws Exception {
        String csv = buildCsv("=1+1", "-2026-10", "@SUM(A1)",
                List.of(row("=1+1", "+t", "\t=cmd")));
        // text metadata cells
        assertTrue(csv.contains("企业,'=1+1,核算期,'-2026-10"), csv);
        assertTrue(csv.contains("适用标准,'@SUM(A1),"));
        // activity row cells
        assertTrue(csv.contains("范围1,'=1+1,"), csv);
        assertTrue(csv.contains(",'+t,"), csv);
        assertTrue(csv.contains(",'\t=cmd"), csv);
    }

    @Test
    void prefixesEachFormulaTriggerCharacter() throws Exception {
        for (String payload : List.of("=1+1", "+1", "-1", "@SUM(A1)", "\tcmd", "\rcmd")) {
            String csv = buildCsv("org", "2026-10", "std", List.of(row(payload, "t", "MANUAL")));
            assertTrue(csv.contains("'" + payload),
                    "payload not neutralized: " + payload + "\n" + csv);
        }
    }

    @Test
    void keepsCommaQuoteAndNewlineEscaping() throws Exception {
        String csv = buildCsv("org", "2026-10", "std",
                List.of(row("say \"hi\", ok", "t,CO2", "line1\nline2")));
        assertTrue(csv.contains("\"say \"\"hi\"\", ok\""), csv);
        assertTrue(csv.contains("\"t,CO2\""), csv);
        assertTrue(csv.contains("\"line1\nline2\""), csv);
    }

    @Test
    void leavesSafeValuesUntouched() throws Exception {
        String csv = buildCsv("贵州示例企业", "2026-10", "CBAM 过渡期报告条例 (EU) 2023/1773",
                List.of(row("外购电力", "tCO2e", "MANUAL")));
        assertTrue(csv.contains("企业,贵州示例企业,核算期,2026-10"), csv);
        assertTrue(csv.contains(",外购电力,1.000000,tCO2e,1.000000,1,1.000000,MANUAL"), csv);
    }
}
