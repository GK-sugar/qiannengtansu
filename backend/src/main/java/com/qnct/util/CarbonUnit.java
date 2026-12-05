package com.qnct.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 碳单位换算：平台以 kgCO2e 作为产品/护照/CBAM 的存储基准，
 * 国家审批表 nat_final_issue 使用 tCO2e。换算只允许走这里，避免业务代码散落 /1000、*1000。
 */
public final class CarbonUnit {

    private static final BigDecimal THOUSAND = new BigDecimal("1000");
    private static final int SCALE = 6;

    private CarbonUnit() {
    }

    /** kgCO2e -> tCO2e（保留 6 位） */
    public static BigDecimal kgToT(BigDecimal kg) {
        return kg == null ? null : kg.divide(THOUSAND, SCALE, RoundingMode.HALF_UP);
    }

    /** tCO2e -> kgCO2e */
    public static BigDecimal tToKg(BigDecimal t) {
        return t == null ? null : t.multiply(THOUSAND);
    }
}
