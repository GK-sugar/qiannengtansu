package com.qnct.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 整改计划生成入参（审批退回/预警事项 → AI 措施 + 预算）
 */
public record RectifyGenerateRequest(
        @NotBlank(message = "事项编号不能为空") @Size(max = 64, message = "事项编号过长") String issueNo,
        @NotBlank(message = "事项描述不能为空") @Size(max = 2000, message = "事项描述最多 2000 字") String topic,
        @Size(max = 16, message = "风险等级过长") String risk,
        @Size(max = 64, message = "来源过长") String source) {
}