package com.qnct.alert;

/**
 * 告警分级（与部署 SLA 对应）：
 *   P0_CRITICAL — 5 分钟内必须响应（验链断裂、生产 DB 挂、大面积 5xx）
 *   P1_HIGH     — 30 分钟内响应（定时任务失败、登录突增、因子全部过期）
 *   P2_WARN     — 工作时间内处理（哈希链块异常告警、单机高负载）
 *   INFO        — 仅记录，不推送
 */
public enum AlertLevel {
    P0_CRITICAL(0, "🔴", "CRITICAL", "5min"),
    P1_HIGH(1, "🟠", "HIGH", "30min"),
    P2_WARN(2, "🟡", "WARN", "business-hours"),
    INFO(3, "🔵", "INFO", "async");

    public final int order;
    public final String emoji;
    public final String label;
    public final String sla;

    AlertLevel(int order, String emoji, String label, String sla) {
        this.order = order;
        this.emoji = emoji;
        this.label = label;
        this.sla = sla;
    }

    public boolean isEnabledBy(AlertLevel minLevel) {
        return this.order <= minLevel.order;
    }
}
