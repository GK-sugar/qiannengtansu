package com.qnct.dto;

import java.math.BigDecimal;

/**
 * 企业核算报告下载参数：产品与产量用于归档键及 F5 碳强度计算。
 */
public record ReportDownloadRequest(
        String period,
        Long productId,
        BigDecimal output,
        String outputUnit) {
}
