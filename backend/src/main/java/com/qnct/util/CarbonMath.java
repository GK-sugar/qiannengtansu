package com.qnct.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;

/**
 * 碳核算纯函数：CBAM 因子、证书成本、直接/间接排放范围判断。
 * 放在 util 里便于单元测试，避免把公式散落在 Controller 中。
 */
public final class CarbonMath {

    /** 欧盟 CBAM 因子年度表（官方口径，不是线性插值） */
    private static final Map<Integer, BigDecimal> CBAM_FACTORS = Map.of(
            2026, new BigDecimal("97.5"),
            2027, new BigDecimal("95.0"),
            2028, new BigDecimal("90.0"),
            2029, new BigDecimal("77.5"),
            2030, new BigDecimal("51.5"),
            2031, new BigDecimal("39.0"),
            2032, new BigDecimal("26.5"),
            2033, new BigDecimal("14.0"),
            2034, BigDecimal.ZERO
    );

    private CarbonMath() {
    }

    /** 2026 年 97.5%，2027 年 95%，…，2034 年 0；2026 年以前按 97.5% 处理 */
    public static BigDecimal cbamFactor(int year) {
        BigDecimal v = CBAM_FACTORS.get(year);
        if (v != null) {
            return v;
        }
        return year < 2026 ? new BigDecimal("97.5") : BigDecimal.ZERO;
    }

    /** 应购证书成本 = 隐含排放 × (1 − CBAM 因子) × EUA 价格 */
    public static BigDecimal cbamCost(BigDecimal embedded, int year, BigDecimal euaPrice) {
        BigDecimal factorRatio = cbamFactor(year).divide(new BigDecimal("100"), 6, RoundingMode.HALF_UP);
        return embedded.multiply(BigDecimal.ONE.subtract(factorRatio))
                .multiply(euaPrice)
                .setScale(2, RoundingMode.HALF_UP);
    }

    /** 钢铁（72/73）、铝（76）目前只计直接排放；水泥/化肥/电力/氢计直接+间接 */
    public static boolean includeIndirect(String cnCode) {
        if (cnCode == null || cnCode.isBlank()) {
            return true;
        }
        String c = cnCode.replaceAll("\\s", "");
        return !(c.startsWith("72") || c.startsWith("73") || c.startsWith("76"));
    }
}
