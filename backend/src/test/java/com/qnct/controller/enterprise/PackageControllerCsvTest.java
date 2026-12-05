package com.qnct.controller.enterprise;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** CSV 导出防公式注入（ISSUE-04）：危险前缀前置单引号，逗号/引号/换行按 RFC 4180 转义。 */
class PackageControllerCsvTest {

    @Test
    void prefixesFormulaInjectionCells() {
        assertEquals("'=1+1", PackageController.escCsv("=1+1"));
        assertEquals("'+SUM(A1:B1)", PackageController.escCsv("+SUM(A1:B1)"));
        assertEquals("'-2+3", PackageController.escCsv("-2+3"));
        assertEquals("'@cmd|' /C calc'!A0", PackageController.escCsv("@cmd|' /C calc'!A0"));
        assertEquals("'\t=t", PackageController.escCsv("\t=t"));
    }

    @Test
    void quotesCommasQuotesAndNewlines() {
        assertEquals("\"a,b\"", PackageController.escCsv("a,b"));
        assertEquals("\"a\"\"b\"", PackageController.escCsv("a\"b"));
        assertEquals("\"a\nb\"", PackageController.escCsv("a\nb"));
    }

    @Test
    void keepsPlainTextAndNullUnchanged() {
        assertEquals("原煤", PackageController.escCsv("原煤"));
        assertEquals("", PackageController.escCsv(null));
        assertEquals("2026-10", PackageController.escCsv("2026-10"));
    }
}
